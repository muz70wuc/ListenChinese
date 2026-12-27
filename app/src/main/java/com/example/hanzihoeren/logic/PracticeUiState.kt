package com.example.hanzihoeren.logic

import com.example.hanzihoeren.data.PracticeMode
import com.example.hanzihoeren.data.WordStatus

/** Word token shown after revealing a sentence in [PracticeUiState.Revealed]. */
data class WordChip(
    val id: Long,
    val hanzi: String,
    val pinyin: String,
    val translation: String,
    val status: WordStatus,
    val weakness: Double,
    val isTarget: Boolean
)

/** State machine for the blind-listening practice flow (`Loading` / `Empty` / `Blind` / `Revealed`). */
sealed interface PracticeUiState {
    val mode: PracticeMode
    val speechRate: Float

    data class Loading(
        override val mode: PracticeMode,
        override val speechRate: Float
    ) : PracticeUiState

    data class Empty(
        override val mode: PracticeMode,
        override val speechRate: Float
    ) : PracticeUiState

    data class Blind(
        override val mode: PracticeMode,
        override val speechRate: Float,
        val sentenceId: Long,
        val charCount: Int,
        val wordCount: Int
    ) : PracticeUiState

    data class Revealed(
        override val mode: PracticeMode,
        override val speechRate: Float,
        val sentenceId: Long,
        val hanzi: String,
        val pinyin: String,
        val translation: String,
        val score: Double,
        val chips: List<WordChip>,
        val missedWordIds: Set<Long>
    ) : PracticeUiState
}
