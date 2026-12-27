package com.example.hanzihoeren.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Data access for per-target pronunciation attempt counts and score sums. */
@Dao
interface PronunciationStatDao {
    @Query("SELECT * FROM pronunciation_stats WHERE targetText = :target")
    suspend fun getStat(target: String): PronunciationStatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStat(stat: PronunciationStatEntity)

    @Query("SELECT * FROM pronunciation_stats")
    fun observeAllStats(): Flow<List<PronunciationStatEntity>>
}
