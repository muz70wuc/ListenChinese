package com.example.hanzihoeren.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Data access for user-defined vocabulary lists and their many-to-many word memberships.
 * Provides exact aggregate counters ([observeCountForList], [observeKnownCountForList]) that
 * are unaffected by search queries or UI pagination limits.
 */
@Dao
interface KnownListDao {
    @Query("SELECT * FROM known_lists ORDER BY createdAt DESC")
    fun observeLists(): Flow<List<KnownListEntity>>

    @Query("SELECT * FROM known_lists")
    suspend fun getAllLists(): List<KnownListEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertList(list: KnownListEntity): Long

    @Query("UPDATE known_lists SET name = :name WHERE id = :id")
    suspend fun updateListName(id: Long, name: String)

    @Query("DELETE FROM known_lists WHERE id = :id")
    suspend fun deleteList(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addWordToList(crossRef: KnownListWordCrossRef)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addWordsToList(crossRefs: List<KnownListWordCrossRef>)

    @Query("DELETE FROM known_list_words WHERE listId = :listId AND wordId = :wordId")
    suspend fun removeWordFromList(listId: Long, wordId: Long)

    @Query("DELETE FROM known_list_words WHERE listId = :listId")
    suspend fun removeAllWordsFromList(listId: Long)

    @Query(
        """
        SELECT w.* FROM words AS w
        JOIN known_list_words AS klw ON klw.wordId = w.id
        WHERE klw.listId = :listId
        ORDER BY w.frequencyRank ASC
        """
    )
    fun observeWordsForList(listId: Long): Flow<List<WordEntity>>

    @Query("SELECT wordId FROM known_list_words WHERE listId = :listId")
    suspend fun getWordIdsForList(listId: Long): List<Long>

    @Query("SELECT listId FROM known_list_words WHERE wordId = :wordId")
    suspend fun getListIdsForWord(wordId: Long): List<Long>

    @Query("SELECT COUNT(*) FROM known_list_words WHERE wordId = :wordId")
    suspend fun getListCountForWord(wordId: Long): Int

    @Query("SELECT COUNT(*) FROM known_list_words WHERE listId = :listId")
    fun observeCountForList(listId: Long): Flow<Int>

    @Query(
        """
        SELECT COUNT(*)
        FROM known_list_words AS klw
        JOIN words AS w ON w.id = klw.wordId
        WHERE klw.listId = :listId AND w.status = 'KNOWN'
        """
    )
    fun observeKnownCountForList(listId: Long): Flow<Int>

    @Query(
        """
        SELECT w.* FROM words AS w 
        JOIN known_list_words AS klw ON klw.wordId = w.id 
        WHERE klw.listId = :listId AND w.status = 'KNOWN'
        """
    )
    suspend fun getKnownWordsForList(listId: Long): List<WordEntity>

    @Query(
        """
        SELECT w.* FROM words AS w 
        JOIN known_list_words AS klw ON klw.wordId = w.id 
        WHERE klw.listId = :listId 
        ORDER BY RANDOM() LIMIT :limit
        """
    )
    suspend fun getRandomWordsForList(listId: Long, limit: Int): List<WordEntity>
}
