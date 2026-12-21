package com.example.hanzihoeren.data

import androidx.room.TypeConverter

class Converters {
    @TypeConverter
    fun fromStatus(status: WordStatus): String = status.name

    @TypeConverter
    fun toStatus(value: String): WordStatus =
        runCatching { WordStatus.valueOf(value) }.getOrDefault(WordStatus.UNKNOWN)
}
