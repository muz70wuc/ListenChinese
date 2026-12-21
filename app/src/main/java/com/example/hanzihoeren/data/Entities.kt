package com.example.hanzihoeren.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class WordStatus { UNKNOWN, LEARNING, KNOWN }

@Entity(
    tableName = "words",
    indices = [Index(value = ["hanzi"], unique = true)]
)
data class WordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hanzi: String,
    val pinyin: String,
    val translation: String,
    val status: WordStatus = WordStatus.UNKNOWN,
    val seenCount: Int = 0,
    val correctCount: Int = 0,
    val wrongCount: Int = 0,
    val frequencyRank: Int,
    val posTag: String
)

@Entity(
    tableName = "sentences",
    indices = [Index(value = ["unknownCount", "lastPracticedAt"])]
)
data class SentenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hanzi: String,
    val pinyin: String,
    val translation: String,
    val unknownCount: Int,
    val length: Int,
    @ColumnInfo(defaultValue = "0") val lastPracticedAt: Long = 0L
)

@Entity(
    tableName = "sentence_words",
    primaryKeys = ["sentenceId", "wordId"],
    foreignKeys = [
        ForeignKey(
            entity = SentenceEntity::class,
            parentColumns = ["id"],
            childColumns = ["sentenceId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = WordEntity::class,
            parentColumns = ["id"],
            childColumns = ["wordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["wordId"])]
)
data class SentenceWordCrossRef(
    val sentenceId: Long,
    val wordId: Long
)

@Entity(tableName = "known_lists")
data class KnownListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "known_list_words",
    primaryKeys = ["listId", "wordId"],
    foreignKeys = [
        ForeignKey(
            entity = KnownListEntity::class,
            parentColumns = ["id"],
            childColumns = ["listId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = WordEntity::class,
            parentColumns = ["id"],
            childColumns = ["wordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["wordId"])]
)
data class KnownListWordCrossRef(
    val listId: Long,
    val wordId: Long
)

data class SentenceWordJoin(
    val sentenceId: Long,
    @Embedded val word: WordEntity
)

data class StatusCount(
    val status: WordStatus,
    val count: Int
)
