package com.example.hanzihoeren.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pronunciation_stats")
data class PronunciationStatEntity(
    @PrimaryKey val targetText: String,
    val attempts: Int = 0,
    val totalScoreSum: Int = 0,
    val lastScore: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val avgScore: Int get() = if (attempts > 0) totalScoreSum / attempts else 0
}
