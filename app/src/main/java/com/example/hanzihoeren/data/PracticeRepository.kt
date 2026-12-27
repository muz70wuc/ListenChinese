package com.example.hanzihoeren.data

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

enum class PracticeMode(val unknownCount: Int) {
    N_PLUS_0(0),
    N_PLUS_1(1)
}

data class RankingConfig(
    val poolSize: Int = 300,
    val cooldownMs: Long = 2 * 60_000L,
    val n1BonusWeight: Double = 2.0,
    val recencyMaxPenalty: Double = 6.0,
    val recencyHalfLifeMs: Long = 6 * 3_600_000L,
    val promoteMinCorrect: Int = 5,
    val promoteMinAccuracy: Double = 0.8
)

data class RankedSentence(
    val sentence: SentenceEntity,
    val words: List<WordEntity>,
    val score: Double,
    /** Nur bei n+1: das eine unbekannte Wort. */
    val targetWord: WordEntity?
)

/**
 * Pure ranking heuristics used for both listening sentence selection and `1..N` quiz weighting.
 */
object Ranking {
    val FLEXIBLE_POS = setOf("NOUN", "VERB", "ADJ", "ADV")
    const val INFLEXIBLE_POS_FACTOR = 0.2

    /** Error-weighted difficulty score with Laplace smoothing so unseen words stay balanced. */
    fun weakness(w: WordEntity): Double {
        val seen = w.seenCount
        return ((w.wrongCount + 1.0) / (seen + 2.0)) * (1.0 + 1.0 / ln(seen + 2.0))
    }

    /** Prioritizes frequent content words (noun/verb/adj/adv) as `n+1` target vocabulary. */
    fun n1Factor(w: WordEntity): Double {
        val pos = if (w.posTag.uppercase() in FLEXIBLE_POS) 1.0 else INFLEXIBLE_POS_FACTOR
        return pos * 1000.0 / (1000.0 + w.frequencyRank)
    }
}

/**
 * Coordinates transactional Room reads/writes across words, sentences, and custom lists.
 * Keeps `sentences.unknownCount` in sync whenever a word transitions into or out of `UNKNOWN`.
 */
class PracticeRepository(
    private val db: AppDatabase,
    private val config: RankingConfig = RankingConfig(),
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val wordDao = db.wordDao()
    private val sentenceDao = db.sentenceDao()
    private val knownListDao = db.knownListDao()

    suspend fun nextSentences(mode: PracticeMode, count: Int = 1, listId: Long? = null): List<RankedSentence> {
        val now = clock()
        val bonusWeight = if (mode == PracticeMode.N_PLUS_1) config.n1BonusWeight else 0.0

        val ids = if (listId != null) {
            sentenceDao.candidateIdsForList(
                unknownCount = mode.unknownCount,
                listId = listId,
                bonusWeight = bonusWeight,
                cooldownCutoff = now - config.cooldownMs,
                limit = config.poolSize
            ).ifEmpty {
                sentenceDao.candidateIdsForList(
                    unknownCount = mode.unknownCount,
                    listId = listId,
                    bonusWeight = bonusWeight,
                    cooldownCutoff = Long.MAX_VALUE,
                    limit = config.poolSize
                )
            }
        } else {
            sentenceDao.candidateIds(
                unknownCount = mode.unknownCount,
                bonusWeight = bonusWeight,
                cooldownCutoff = now - config.cooldownMs,
                limit = config.poolSize
            ).ifEmpty {
                sentenceDao.candidateIds(
                    unknownCount = mode.unknownCount,
                    bonusWeight = bonusWeight,
                    cooldownCutoff = Long.MAX_VALUE,
                    limit = config.poolSize
                )
            }
        }
        if (ids.isEmpty()) return emptyList()

        val sentences = sentenceDao.getByIds(ids)
        val wordsBySentence = sentenceDao.getWordsForSentences(ids)
            .groupBy({ it.sentenceId }, { it.word })

        return withContext(Dispatchers.Default) {
            sentences
                .map { s -> rank(mode, s, wordsBySentence[s.id].orEmpty(), now) }
                .sortedByDescending { it.score }
                .take(count)
        }
    }

    suspend fun nextSentence(mode: PracticeMode, listId: Long? = null): RankedSentence? =
        nextSentences(mode, 1, listId).firstOrNull()

    private fun rank(
        mode: PracticeMode,
        sentence: SentenceEntity,
        words: List<WordEntity>,
        now: Long
    ): RankedSentence {
        val weaknessSum = words.sumOf { Ranking.weakness(it) }
        val target = if (mode == PracticeMode.N_PLUS_1) {
            words.firstOrNull { it.status == WordStatus.UNKNOWN }
        } else null
        val bonus = target?.let { config.n1BonusWeight * Ranking.n1Factor(it) } ?: 0.0
        val penalty = recencyPenalty(sentence.lastPracticedAt, now)
        return RankedSentence(
            sentence = sentence,
            words = words,
            score = weaknessSum + bonus - penalty,
            targetWord = target
        )
    }

    private fun recencyPenalty(lastPracticedAt: Long, now: Long): Double {
        if (lastPracticedAt <= 0L) return 0.0
        val elapsed = max(0L, now - lastPracticedAt).toDouble()
        return config.recencyMaxPenalty * 0.5.pow(elapsed / config.recencyHalfLifeMs)
    }

    suspend fun recordPractice(sentenceId: Long, wordResults: Map<Long, Boolean>) {
        db.withTransaction {
            for ((wordId, correct) in wordResults) {
                wordDao.incrementStats(
                    wordId = wordId,
                    correctInc = if (correct) 1 else 0,
                    wrongInc = if (correct) 0 else 1
                )
                val word = wordDao.getById(wordId) ?: continue
                val next = nextStatus(word, correct)
                if (next != word.status) applyStatusChange(wordId, word.status, next)
            }
            sentenceDao.touch(sentenceId, clock())
        }
    }

    suspend fun setWordStatus(wordId: Long, newStatus: WordStatus) {
        db.withTransaction {
            val old = wordDao.getStatus(wordId) ?: return@withTransaction
            if (old != newStatus) applyStatusChange(wordId, old, newStatus)
        }
    }

    private suspend fun applyStatusChange(wordId: Long, old: WordStatus, new: WordStatus) {
        wordDao.updateStatus(wordId, new)
        val delta = (if (new == WordStatus.UNKNOWN) 1 else 0) -
                (if (old == WordStatus.UNKNOWN) 1 else 0)
        if (delta != 0) sentenceDao.applyUnknownDelta(wordId, delta)
    }

    private fun nextStatus(word: WordEntity, correct: Boolean): WordStatus = when (word.status) {
        WordStatus.UNKNOWN -> WordStatus.LEARNING
        WordStatus.LEARNING -> {
            val accuracy = if (word.seenCount > 0) word.correctCount.toDouble() / word.seenCount else 0.0
            if (correct &&
                word.correctCount >= config.promoteMinCorrect &&
                accuracy >= config.promoteMinAccuracy
            ) WordStatus.KNOWN else WordStatus.LEARNING
        }
        WordStatus.KNOWN -> if (correct) WordStatus.KNOWN else WordStatus.LEARNING
    }

    suspend fun rebuildUnknownCounts() = sentenceDao.recomputeAllUnknownCounts()

    fun observeLists(): Flow<List<KnownListEntity>> = knownListDao.observeLists()

    suspend fun createList(name: String): Long = knownListDao.insertList(KnownListEntity(name = name))

    suspend fun renameList(listId: Long, name: String) = knownListDao.updateListName(listId, name)

    suspend fun duplicateList(listId: Long, newName: String): Long {
        return db.withTransaction {
            val newListId = createList(newName)
            val wordIds = knownListDao.getWordIdsForList(listId)
            val refs = wordIds.map { KnownListWordCrossRef(newListId, it) }
            knownListDao.addWordsToList(refs)
            newListId
        }
    }

    suspend fun copyWordsBetweenLists(fromListId: Long, toListId: Long) {
        db.withTransaction {
            val wordIds = knownListDao.getWordIdsForList(fromListId)
            for (wId in wordIds) {
                addWordToList(toListId, wId)
            }
        }
    }

    suspend fun moveWordsBetweenLists(fromListId: Long, toListId: Long) {
        db.withTransaction {
            val wordIds = knownListDao.getWordIdsForList(fromListId)
            for (wId in wordIds) {
                addWordToList(toListId, wId)
                removeWordFromList(fromListId, wId)
            }
        }
    }

    suspend fun toggleWordInList(listId: Long, wordId: Long) {
        db.withTransaction {
            val currentListIds = knownListDao.getListIdsForWord(wordId)
            if (listId in currentListIds) {
                removeWordFromList(listId, wordId)
            } else {
                addWordToList(listId, wordId)
            }
        }
    }

    suspend fun deleteList(listId: Long) {
        db.withTransaction {
            val wordIds = knownListDao.getWordIdsForList(listId)
            knownListDao.deleteList(listId)
            for (wordId in wordIds) {
                val remaining = knownListDao.getListCountForWord(wordId)
                if (remaining == 0) {
                    val old = wordDao.getStatus(wordId) ?: WordStatus.KNOWN
                    if (old == WordStatus.KNOWN) {
                        applyStatusChange(wordId, WordStatus.KNOWN, WordStatus.UNKNOWN)
                    }
                }
            }
        }
    }

    suspend fun addWordToList(listId: Long, wordId: Long) {
        db.withTransaction {
            knownListDao.addWordToList(KnownListWordCrossRef(listId, wordId))
            val old = wordDao.getStatus(wordId) ?: WordStatus.UNKNOWN
            if (old != WordStatus.KNOWN) {
                applyStatusChange(wordId, old, WordStatus.KNOWN)
            }
        }
    }

    suspend fun removeWordFromList(listId: Long, wordId: Long) {
        db.withTransaction {
            knownListDao.removeWordFromList(listId, wordId)
            val remaining = knownListDao.getListCountForWord(wordId)
            if (remaining == 0) {
                val old = wordDao.getStatus(wordId) ?: WordStatus.KNOWN
                if (old == WordStatus.KNOWN) {
                    applyStatusChange(wordId, WordStatus.KNOWN, WordStatus.UNKNOWN)
                }
            }
        }
    }

    suspend fun getListIdsForWord(wordId: Long): List<Long> = knownListDao.getListIdsForWord(wordId)

    suspend fun updateWordLists(wordId: Long, selectedListIds: Set<Long>) {
        db.withTransaction {
            val currentIds = knownListDao.getListIdsForWord(wordId).toSet()
            val toAdd = selectedListIds - currentIds
            val toRemove = currentIds - selectedListIds

            for (lId in toAdd) {
                addWordToList(lId, wordId)
            }
            for (lId in toRemove) {
                removeWordFromList(lId, wordId)
            }
        }
    }

    fun observeWordsForList(listId: Long): Flow<List<WordEntity>> = knownListDao.observeWordsForList(listId)

    fun observeSentenceCount(mode: PracticeMode): Flow<Int> =
        sentenceDao.observeCount(mode.unknownCount)

    fun observeStatusCounts(): Flow<List<StatusCount>> = wordDao.observeStatusCounts()

    fun observeTotalCount(): Flow<Int> = wordDao.observeTotalCount()

    fun observeKnownCount(): Flow<Int> = wordDao.observeKnownCount()

    fun observeCountForList(listId: Long): Flow<Int> = knownListDao.observeCountForList(listId)

    fun observeAllWords(): Flow<List<WordEntity>> = wordDao.observeAllWords()

    fun observeActiveWords(): Flow<List<WordEntity>> = wordDao.observeActiveWords()

    fun observeKnownWords(): Flow<List<WordEntity>> = wordDao.observeKnownWords()

    fun observeSearchWords(query: String): Flow<List<WordEntity>> = wordDao.observeSearchWords(query)

    fun observeActiveSearchWords(query: String): Flow<List<WordEntity>> = wordDao.observeActiveSearchWords(query)

    fun observeKnownSearchWords(query: String): Flow<List<WordEntity>> = wordDao.observeKnownSearchWords(query)

    fun observeWordsForListSearch(listId: Long, query: String): Flow<List<WordEntity>> = wordDao.observeWordsForListSearch(listId, query)
}
