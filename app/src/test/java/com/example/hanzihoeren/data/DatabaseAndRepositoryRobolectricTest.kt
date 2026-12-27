package com.example.hanzihoeren.data

import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseAndRepositoryRobolectricTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: PracticeRepository

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PracticeRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun insertWords(count: Int, status: WordStatus = WordStatus.UNKNOWN): List<Long> {
        val ids = mutableListOf<Long>()
        val sqlDb = db.openHelper.writableDatabase
        sqlDb.beginTransaction()
        try {
            for (i in 1..count) {
                val hanzi = "词$i"
                val stmt = sqlDb.compileStatement(
                    "INSERT INTO words (hanzi, pinyin, translation, status, seenCount, correctCount, wrongCount, frequencyRank, posTag) VALUES (?, ?, ?, ?, 0, 0, 0, ?, 'NOUN')"
                )
                stmt.bindString(1, hanzi)
                stmt.bindString(2, "ci$i")
                stmt.bindString(3, "word $i")
                stmt.bindString(4, status.name)
                stmt.bindLong(5, i.toLong())
                ids.add(stmt.executeInsert())
            }
            sqlDb.setTransactionSuccessful()
        } finally {
            sqlDb.endTransaction()
        }
        return ids
    }

    private fun insertSentence(hanzi: String, wordIds: List<Long>): Long {
        val sqlDb = db.openHelper.writableDatabase
        var sentenceId = 0L
        sqlDb.beginTransaction()
        try {
            val sStmt = sqlDb.compileStatement(
                "INSERT INTO sentences (hanzi, pinyin, translation, unknownCount, length, lastPracticedAt) VALUES (?, 'pinyin', 'trans', 0, ?, 0)"
            )
            sStmt.bindString(1, hanzi)
            sStmt.bindLong(2, hanzi.length.toLong())
            sentenceId = sStmt.executeInsert()

            for (wId in wordIds) {
                val swStmt = sqlDb.compileStatement(
                    "INSERT INTO sentence_words (sentenceId, wordId) VALUES (?, ?)"
                )
                swStmt.bindLong(1, sentenceId)
                swStmt.bindLong(2, wId)
                swStmt.executeInsert()
            }
            sqlDb.setTransactionSuccessful()
        } finally {
            sqlDb.endTransaction()
        }
        return sentenceId
    }

    @Test
    fun listStats_ignoreSearchFilterAnd150Limit() = runTest {
        val wordIds = insertWords(170, WordStatus.UNKNOWN)
        val listId = repository.createList("BigList")

        for (id in wordIds) {
            repository.addWordToList(listId, id)
        }
        // Mark 20 entries in the list as UNKNOWN manually
        for (id in wordIds.take(20)) {
            repository.setWordStatus(id, WordStatus.UNKNOWN)
        }

        // Search query is capped at 150 rows and further reduced by filter
        val searchAll = db.wordDao().observeWordsForListSearch(listId, "").first()
        val searchNarrow = db.wordDao().observeWordsForListSearch(listId, "词17").first()
        assertEquals(150, searchAll.size)
        assertTrue(searchNarrow.size < 10)

        // Exact DAO statistics stay unaffected by search or 150 limit
        val total = db.knownListDao().observeCountForList(listId).first()
        val known = db.knownListDao().observeKnownCountForList(listId).first()
        assertEquals(170, total)
        assertEquals(150, known)
    }

    @Test
    fun knownWordQueries_returnFullPoolBeyond100AndExcludeUnknownInList() = runTest {
        val wordIds = insertWords(130, WordStatus.UNKNOWN)
        val listId = repository.createList("HSK")
        for (id in wordIds) {
            repository.addWordToList(listId, id)
        }
        repository.setWordStatus(wordIds.first(), WordStatus.UNKNOWN)

        val allKnown = db.wordDao().getAllKnownWords()
        val listKnown = db.knownListDao().getKnownWordsForList(listId)

        assertEquals(129, allKnown.size)
        assertEquals(129, listKnown.size)
        assertTrue(listKnown.all { it.status == WordStatus.KNOWN })
    }

    @Test
    fun listCrud_duplicateRenameAndDeleteKeepSharedWordsKnown() = runTest {
        val ids = insertWords(3, WordStatus.UNKNOWN)
        val listA = repository.createList("Liste A")
        repository.addWordToList(listA, ids[0])
        repository.addWordToList(listA, ids[1])

        repository.renameList(listA, "Liste A Neu")
        val listB = repository.duplicateList(listA, "Liste B")
        repository.addWordToList(listA, ids[2]) // only in A

        val lists = repository.observeLists().first()
        assertTrue(lists.any { it.id == listA && it.name == "Liste A Neu" })
        assertEquals(2, db.knownListDao().getWordIdsForList(listB).size)

        repository.deleteList(listA)

        // Shared words stay KNOWN; word only in A falls back to UNKNOWN
        assertEquals(WordStatus.KNOWN, db.wordDao().getStatus(ids[0]))
        assertEquals(WordStatus.KNOWN, db.wordDao().getStatus(ids[1]))
        assertEquals(WordStatus.UNKNOWN, db.wordDao().getStatus(ids[2]))
    }

    @Test
    fun recordPractice_promotesDemotesAndUpdatesUnknownCount() = runTest {
        val (wId) = insertWords(1, WordStatus.UNKNOWN)
        val sId = insertSentence("词1", listOf(wId))
        repository.rebuildUnknownCounts()
        assertEquals(1, db.sentenceDao().getByIds(listOf(sId)).first().unknownCount)

        // First practice: UNKNOWN -> LEARNING, unknownCount becomes 0
        repository.recordPractice(sId, mapOf(wId to true))
        assertEquals(WordStatus.LEARNING, db.wordDao().getStatus(wId))
        assertEquals(0, db.sentenceDao().getByIds(listOf(sId)).first().unknownCount)

        // Four more correct answers -> 5/5 (100% >= 80%) -> KNOWN
        repeat(4) {
            repository.recordPractice(sId, mapOf(wId to true))
        }
        assertEquals(WordStatus.KNOWN, db.wordDao().getStatus(wId))

        // One miss on KNOWN -> demotes to LEARNING
        repository.recordPractice(sId, mapOf(wId to false))
        assertEquals(WordStatus.LEARNING, db.wordDao().getStatus(wId))
    }

    @Test
    fun listBatchActions_copyMoveAndUpdateWordLists() = runTest {
        val ids = insertWords(3, WordStatus.UNKNOWN)
        val listA = repository.createList("A")
        val listB = repository.createList("B")
        val listC = repository.createList("C")

        repository.addWordToList(listA, ids[0])
        repository.addWordToList(listA, ids[1])

        // Copy A -> B keeps A intact
        repository.copyWordsBetweenLists(listA, listB)
        assertEquals(2, db.knownListDao().getWordIdsForList(listA).size)
        assertEquals(2, db.knownListDao().getWordIdsForList(listB).size)

        // Move A -> C empties A and keeps words KNOWN because they are in C
        repository.moveWordsBetweenLists(listA, listC)
        assertEquals(0, db.knownListDao().getWordIdsForList(listA).size)
        assertEquals(2, db.knownListDao().getWordIdsForList(listC).size)
        assertEquals(WordStatus.KNOWN, db.wordDao().getStatus(ids[0]))

        // Batch assign word 2 to A and C, then clear all memberships -> reverts to UNKNOWN
        repository.updateWordLists(ids[2], setOf(listA, listC))
        assertEquals(setOf(listA, listC), repository.getListIdsForWord(ids[2]).toSet())
        assertEquals(WordStatus.KNOWN, db.wordDao().getStatus(ids[2]))

        repository.updateWordLists(ids[2], emptySet())
        assertTrue(repository.getListIdsForWord(ids[2]).isEmpty())
        assertEquals(WordStatus.UNKNOWN, db.wordDao().getStatus(ids[2]))
    }
}
