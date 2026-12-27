package com.example.hanzihoeren.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.hanzihoeren.data.KnownListEntity
import com.example.hanzihoeren.logic.CharacterPracticeItem
import com.example.hanzihoeren.logic.SpeechPracticeItem
import com.example.hanzihoeren.logic.SpeechPracticeViewModel
import com.example.hanzihoeren.logic.TestQuestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ComponentsComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun testPractice_emptyPool_showsEmptyStateNotCompleted() {
        composeRule.setContent {
            MaterialTheme {
                TestPracticeContent(
                    lists = emptyList(),
                    selectedListId = null,
                    targetQuestionCount = 10,
                    availableCount = 0,
                    questions = emptyList(),
                    currentIndex = 0,
                    selectedAnswer = null,
                    correctCount = 0,
                    isCompleted = false,
                    errorMessage = null,
                    onSelectList = {},
                    onSetQuestionCount = { _, _ -> },
                    onReloadTest = {},
                    onSelectAnswer = {},
                    onNextQuestion = {},
                    onClearError = {},
                    onSpeak = {}
                )
            }
        }

        composeRule.onNodeWithText("Keine bekannten Vokabeln im ausgewählten Scope.\nMarkiere Vokabeln als „Bekannt“.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Test beendet!").assertDoesNotExist()
    }

    @Test
    fun testPractice_oneToNControls_incrementDecrementAndSelectAll() {
        var count by mutableIntStateOf(3)
        val questions = (1L..7L).map {
            TestQuestion(
                prompt = "字$it",
                pinyin = "zi$it",
                options = listOf("a", "b", "c", "d"),
                correctOptionIndex = 0,
                wordId = it
            )
        }

        composeRule.setContent {
            MaterialTheme {
                TestPracticeContent(
                    lists = listOf(KnownListEntity(id = 1L, name = "HSK1")),
                    selectedListId = null,
                    targetQuestionCount = count,
                    availableCount = 7,
                    questions = questions.take(count),
                    currentIndex = 0,
                    selectedAnswer = null,
                    correctCount = 0,
                    isCompleted = false,
                    errorMessage = null,
                    onSelectList = {},
                    onSetQuestionCount = { next, _ -> count = next },
                    onReloadTest = {},
                    onSelectAnswer = {},
                    onNextQuestion = {},
                    onClearError = {},
                    onSpeak = {}
                )
            }
        }

        composeRule.onNodeWithTag("test_count_label").assertIsDisplayed()
        composeRule.onNodeWithText("Fragen: 3 / 7").assertIsDisplayed()

        composeRule.onNodeWithTag("test_count_inc").performClick()
        assertEquals(4, count)
        composeRule.onNodeWithText("Fragen: 4 / 7").assertIsDisplayed()

        composeRule.onNodeWithTag("test_count_dec").performClick()
        assertEquals(3, count)

        composeRule.onNodeWithText("Alle (7)").performClick()
        assertEquals(7, count)
        composeRule.onNodeWithText("Fragen: 7 / 7").assertIsDisplayed()
    }

    @Test
    fun characterPractice_templateChip_togglesGuideTemplate() {
        var showTemplate by mutableStateOf(true)

        composeRule.setContent {
            MaterialTheme {
                CharacterPracticeContent(
                    lists = listOf(KnownListEntity(id = 1L, name = "HSK1")),
                    selectedListId = 1L,
                    practiceItems = listOf(
                        CharacterPracticeItem(
                            character = "好",
                            pinyin = "hǎo",
                            translation = "gut",
                            stat = null
                        )
                    ),
                    currentIndex = 0,
                    lastScore = null,
                    showGuideTemplate = showTemplate,
                    onToggleGuideTemplate = { showTemplate = !showTemplate },
                    onSelectSet = {},
                    onSubmitDrawing = { _, _ -> },
                    onNextItem = {},
                    onSpeak = {}
                )
            }
        }

        composeRule.onNodeWithText("Vorlage").performClick()
        assertFalse(showTemplate)
        composeRule.onNodeWithText("Vorlage").performClick()
        assertTrue(showTemplate)
    }

    @Test
    fun speechPractice_wordAndSentenceModes_andCustomReferenceControls() {
        var isWordMode by mutableStateOf(true)
        var hasCustomRef by mutableStateOf(false)
        var importCalls = 0
        var resetCalls = 0

        composeRule.setContent {
            MaterialTheme {
                SpeechPracticeContent(
                    lists = emptyList(),
                    selectedListId = null,
                    practiceModeWord = isWordMode,
                    practiceItems = if (isWordMode) {
                        listOf(SpeechPracticeItem(1L, "你好", "nǐ hǎo", "hallo", isSentence = false))
                    } else {
                        listOf(SpeechPracticeItem(2L, "你好吗？", "nǐ hǎo ma?", "wie geht's?", isSentence = true))
                    },
                    currentIndex = 0,
                    isRecording = false,
                    liveLevel = 0f,
                    errorMessage = null,
                    lastResult = SpeechPracticeViewModel.SpeechResult("你好", 100, 85, 95, isSentence = !isWordMode),
                    pronunciationStats = emptyList(),
                    hasCustomReference = hasCustomRef,
                    onSelectList = {},
                    onSelectMode = { isWordMode = it },
                    onToggleRecording = {},
                    onPlayRecording = {},
                    onEvaluate = {},
                    onPlayReference = {},
                    onImportReference = {
                        importCalls += 1
                        hasCustomRef = true
                    },
                    onResetReference = {
                        resetCalls += 1
                        hasCustomRef = false
                    },
                    onNextItem = {},
                    onClearError = {}
                )
            }
        }

        composeRule.onNodeWithText("Einzelwörter · Aufnahme max. 8 s").assertIsDisplayed()
        composeRule.onNodeWithText("Wort 1 von 1").assertIsDisplayed()
        composeRule.onNodeWithText("Referenz: TTS (Standard)").assertIsDisplayed()
        composeRule.onNodeWithText("Reset").assertDoesNotExist()

        composeRule.onNodeWithText("Import").performClick()
        assertEquals(1, importCalls)
        composeRule.onNodeWithText("Referenz: Eigene Audio").assertIsDisplayed()
        composeRule.onNodeWithText("Reset").performClick()
        assertEquals(1, resetCalls)
        composeRule.onNodeWithText("Referenz: TTS (Standard)").assertIsDisplayed()

        composeRule.onNodeWithText("Satz-Modus").performClick()
        composeRule.onNodeWithText("n+0-Sätze · Aufnahme max. 15 s").assertIsDisplayed()
        composeRule.onNodeWithText("Satz 1 von 1").assertIsDisplayed()
    }
}
