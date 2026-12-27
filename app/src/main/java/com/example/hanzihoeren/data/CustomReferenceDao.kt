package com.example.hanzihoeren.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** Data access mapping a target word/sentence to an optional user-imported reference WAV path. */
@Dao
interface CustomReferenceDao {
    @Query("SELECT audioPath FROM custom_reference_audio WHERE targetText = :target")
    suspend fun getReferencePath(target: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReference(ref: CustomReferenceEntity)

    @Query("DELETE FROM custom_reference_audio WHERE targetText = :target")
    suspend fun deleteReference(target: String)
}
