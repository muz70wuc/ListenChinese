package com.example.hanzihoeren.data

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Data access for dictionary entries, search views (capped at 150 rows), and word learning stats. */
@Dao
interface WordDao {
    @Query("SELECT * FROM words WHERE id = :wordId")
    suspend fun getById(wordId: Long): WordEntity?

    @Query("SELECT * FROM words WHERE hanzi = :hanzi LIMIT 1")
    suspend fun getByHanzi(hanzi: String): WordEntity?

    @Query("SELECT status FROM words WHERE id = :wordId")
    suspend fun getStatus(wordId: Long): WordStatus?

    @Query("UPDATE words SET status = :status WHERE id = :wordId")
    suspend fun updateStatus(wordId: Long, status: WordStatus)

    @Query(
        """
        UPDATE words
        SET seenCount = seenCount + 1,
            correctCount = correctCount + :correctInc,
            wrongCount = wrongCount + :wrongInc
        WHERE id = :wordId
        """
    )
    suspend fun incrementStats(wordId: Long, correctInc: Int, wrongInc: Int)

    @Query("SELECT status AS status, COUNT(*) AS count FROM words GROUP BY status")
    fun observeStatusCounts(): Flow<List<StatusCount>>

    @Query("SELECT COUNT(*) FROM words")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM words WHERE status = 'KNOWN'")
    fun observeKnownCount(): Flow<Int>

    @Query("SELECT * FROM words ORDER BY frequencyRank ASC")
    fun observeAllWords(): Flow<List<WordEntity>>

    @Query("SELECT * FROM words WHERE status != 'KNOWN' ORDER BY frequencyRank ASC")
    fun observeActiveWords(): Flow<List<WordEntity>>

    @Query("SELECT * FROM words WHERE status = 'KNOWN' ORDER BY frequencyRank ASC")
    fun observeKnownWords(): Flow<List<WordEntity>>

    @Query("SELECT * FROM words WHERE id != :excludeId ORDER BY RANDOM() LIMIT 3")
    suspend fun getRandomDistractors(excludeId: Long): List<WordEntity>

    @Query("SELECT * FROM words WHERE status = 'KNOWN' ORDER BY RANDOM() LIMIT :limit")
    suspend fun getRandomKnownWords(limit: Int): List<WordEntity>

    @Query("SELECT * FROM words WHERE status = 'KNOWN'")
    suspend fun getAllKnownWords(): List<WordEntity>

    @Query(
        """
        SELECT * FROM words 
        WHERE (:query = '' OR hanzi LIKE '%' || :query || '%' OR pinyin LIKE '%' || :query || '%' OR translation LIKE '%' || :query || '%')
        ORDER BY frequencyRank ASC 
        LIMIT 150
        """
    )
    fun observeSearchWords(query: String): Flow<List<WordEntity>>

    @Query(
        """
        SELECT * FROM words 
        WHERE status != 'KNOWN' 
          AND (:query = '' OR hanzi LIKE '%' || :query || '%' OR pinyin LIKE '%' || :query || '%' OR translation LIKE '%' || :query || '%')
        ORDER BY frequencyRank ASC 
        LIMIT 150
        """
    )
    fun observeActiveSearchWords(query: String): Flow<List<WordEntity>>

    @Query(
        """
        SELECT * FROM words 
        WHERE status = 'KNOWN' 
          AND (:query = '' OR hanzi LIKE '%' || :query || '%' OR pinyin LIKE '%' || :query || '%' OR translation LIKE '%' || :query || '%')
        ORDER BY frequencyRank ASC 
        LIMIT 150
        """
    )
    fun observeKnownSearchWords(query: String): Flow<List<WordEntity>>

    @Query(
        """
        SELECT w.* FROM words AS w
        JOIN known_list_words AS klw ON klw.wordId = w.id
        WHERE klw.listId = :listId
          AND (:query = '' OR w.hanzi LIKE '%' || :query || '%' OR w.pinyin LIKE '%' || :query || '%' OR w.translation LIKE '%' || :query || '%')
        ORDER BY w.frequencyRank ASC
        LIMIT 150
        """
    )
    fun observeWordsForListSearch(listId: Long, query: String): Flow<List<WordEntity>>
}
