package com.example.hanzihoeren.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "custom_reference_audio")
data class CustomReferenceEntity(
    @PrimaryKey val targetText: String,
    val audioPath: String
)
