package com.example.hanzihoeren.data

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Data access for Tatoeba sentences and their `unknownCount` cache.
 * Candidate queries rank by smoothed word error rate plus optional `n+1` target bonus.
 */
@Dao
interface SentenceDao {
    @Query(
        """
        SELECT s.id
        FROM sentences AS s
        JOIN sentence_words AS sw ON sw.sentenceId = s.id
        JOIN words AS w ON w.id = sw.wordId
        WHERE s.unknownCount = :unknownCount
          AND s.lastPracticedAt < :cooldownCutoff
        GROUP BY s.id
        ORDER BY
            SUM((w.wrongCount + 1.0) / (w.seenCount + 2.0))
            + :bonusWeight * MAX(
                CASE WHEN w.status = 'UNKNOWN' THEN
                    (CASE WHEN w.posTag IN ('NOUN', 'VERB', 'ADJ', 'ADV') THEN 1.0 ELSE 0.2 END)
                    * 1000.0 / (1000.0 + w.frequencyRank)
                ELSE 0.0 END
            ) DESC
        LIMIT :limit
        """
    )
    suspend fun candidateIds(
        unknownCount: Int,
        bonusWeight: Double,
        cooldownCutoff: Long,
        limit: Int
    ): List<Long>

    @Query("SELECT * FROM sentences WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<SentenceEntity>

    @Query(
        """
        SELECT sw.sentenceId AS sentenceId, w.*
        FROM sentence_words AS sw
        JOIN words AS w ON w.id = sw.wordId
        WHERE sw.sentenceId IN (:sentenceIds)
        """
    )
    suspend fun getWordsForSentences(sentenceIds: List<Long>): List<SentenceWordJoin>

    @Query(
        """
        UPDATE sentences
        SET unknownCount = unknownCount + :delta
        WHERE id IN (SELECT sentenceId FROM sentence_words WHERE wordId = :wordId)
        """
    )
    suspend fun applyUnknownDelta(wordId: Long, delta: Int)

    @Query(
        """
        UPDATE sentences
        SET unknownCount = (
            SELECT COUNT(*)
            FROM sentence_words AS sw
            JOIN words AS w ON w.id = sw.wordId
            WHERE sw.sentenceId = sentences.id AND w.status = 'UNKNOWN'
        )
        """
    )
    suspend fun recomputeAllUnknownCounts()

    @Query("UPDATE sentences SET lastPracticedAt = :timestamp WHERE id = :sentenceId")
    suspend fun touch(sentenceId: Long, timestamp: Long)

    @Query("SELECT COUNT(*) FROM sentences WHERE unknownCount = :unknownCount")
    fun observeCount(unknownCount: Int): Flow<Int>

    @Query(
        """
        SELECT s.id
        FROM sentences AS s
        JOIN sentence_words AS sw ON sw.sentenceId = s.id
        JOIN words AS w ON w.id = sw.wordId
        JOIN known_list_words AS klw ON klw.wordId = w.id
        WHERE s.unknownCount = :unknownCount
          AND klw.listId = :listId
          AND s.lastPracticedAt < :cooldownCutoff
        GROUP BY s.id
        ORDER BY
            SUM((w.wrongCount + 1.0) / (w.seenCount + 2.0))
            + :bonusWeight * MAX(
                CASE WHEN w.status = 'UNKNOWN' THEN
                    (CASE WHEN w.posTag IN ('NOUN', 'VERB', 'ADJ', 'ADV') THEN 1.0 ELSE 0.2 END)
                    * 1000.0 / (1000.0 + w.frequencyRank)
                ELSE 0.0 END
            ) DESC
        LIMIT :limit
        """
    )
    suspend fun candidateIdsForList(
        unknownCount: Int,
        listId: Long,
        bonusWeight: Double,
        cooldownCutoff: Long,
        limit: Int
    ): List<Long>

    @Query(
        """
        SELECT DISTINCT s.* FROM sentences AS s
        JOIN sentence_words AS sw ON sw.sentenceId = s.id
        WHERE sw.wordId IN (:wordIds)
        ORDER BY RANDOM() LIMIT :limit
        """
    )
    suspend fun getRandomSentencesForWords(wordIds: List<Long>, limit: Int): List<SentenceEntity>

    @Query("SELECT * FROM sentences WHERE id != :excludeId ORDER BY RANDOM() LIMIT 3")
    suspend fun getRandomSentenceDistractors(excludeId: Long): List<SentenceEntity>
}
