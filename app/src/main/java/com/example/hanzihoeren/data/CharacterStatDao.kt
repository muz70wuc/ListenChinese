package com.example.hanzihoeren.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CharacterStatDao {
    @Query("SELECT * FROM character_stats WHERE character = :character")
    suspend fun getStat(character: String): CharacterStatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStat(stat: CharacterStatEntity)

    @Query("SELECT * FROM character_stats")
    fun observeAllStats(): Flow<List<CharacterStatEntity>>
}
