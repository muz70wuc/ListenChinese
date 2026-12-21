package com.example.hanzihoeren.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "character_stats")
data class CharacterStatEntity(
    @PrimaryKey val character: String,
    val attempts: Int = 0,
    val totalScoreSum: Int = 0,
    val lastScore: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val avgScore: Int get() = if (attempts > 0) totalScoreSum / attempts else 0
}
