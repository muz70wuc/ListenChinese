package com.example.hanzihoeren.ui

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hanzihoeren.MainActivity
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainAppNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun grantAudioPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.uiAutomation.grantRuntimePermission(
                instrumentation.targetContext.packageName,
                Manifest.permission.RECORD_AUDIO
            )
        }
    }

    @Test
    fun navigateAcrossAllFiveTabs_andVerifyCoreControls() {
        // Tab 0: Üben
        composeRule.onNodeWithText("Üben").assertIsDisplayed()
        composeRule.onNodeWithText("n+0 (Intensiv)").assertIsDisplayed()
        composeRule.onNodeWithText("n+1 (Erweitern)").assertIsDisplayed()

        // Tab 1: Vokabeln
        composeRule.onNodeWithText("Vokabeln").performClick()
        composeRule.onNodeWithText("Alle").assertIsDisplayed()
        composeRule.onAllNodesWithText("Bekannt").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Listen").assertIsDisplayed()

        // Tab 2: Schreiben
        composeRule.onNodeWithText("Schreiben").performClick()
        composeRule.onNodeWithText("Schreiben (Tianzige)").assertIsDisplayed()
        composeRule.onNodeWithText("Vorlage").assertIsDisplayed()
        composeRule.onNodeWithText("Vorlage").performClick()
        composeRule.onNodeWithText("Vorlage").performClick()

        // Tab 3: Testen
        composeRule.onNodeWithText("Testen").performClick()
        composeRule.onNodeWithText("Alle Bekannten").assertIsDisplayed()

        // Tab 4: Sprechen
        composeRule.onNodeWithText("Sprechen").performClick()
        composeRule.onNodeWithText("Aussprache-Training (Sprechen)").assertIsDisplayed()
        composeRule.onNodeWithText("Wort-Modus").assertIsDisplayed()
        composeRule.onNodeWithText("Satz-Modus").performClick()
        composeRule.onNodeWithText("n+0-Sätze · Aufnahme max. 15 s").assertIsDisplayed()
        composeRule.onNodeWithText("Wort-Modus").performClick()
        composeRule.onNodeWithText("Einzelwörter · Aufnahme max. 8 s").assertIsDisplayed()
    }

    @Test
    fun vocabularyListLifecycle_createAssignToggleDuplicateAndDelete() {
        val listName = "E2E_TestListe"
        composeRule.onNodeWithText("Vokabeln").performClick()

        // Wait for vocabulary words from seed.db to render
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithContentDescription("In Listen verwalten")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Create list
        composeRule.onNodeWithContentDescription("Neue Liste erstellen").performClick()
        composeRule.onNodeWithText("z. B. HSK1, HSK2, Prüfung").performTextInput(listName)
        composeRule.onNodeWithText("Erstellen").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(listName).fetchSemanticsNodes().isNotEmpty()
        }

        // Switch to Alle and assign first word via '+' dropdown
        composeRule.onNodeWithText("Alle").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("In Listen verwalten")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithContentDescription("In Listen verwalten").onFirst().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(listName).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText(listName).onFirst().performClick()
        Espresso.pressBack()

        // Verify list shows 1 / 1 bekannt in Listen tab
        composeRule.onNodeWithText("Listen").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Statistik: 1 / 1 bekannt (100%)")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Toggle word Bekannt -> Unbekannt inside list and verify live list stats update
        composeRule.onAllNodesWithText("Bekannt").fetchSemanticsNodes().let {
            // Index 0 is the "Bekannt" tab, last is the word FilterChip
            val chipCount = it.size
            composeRule.onAllNodesWithText("Bekannt")[chipCount - 1].performClick()
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Statistik: 0 / 1 bekannt (0%)")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Toggle back Unbekannt -> Bekannt
        composeRule.onAllNodesWithText("Unbekannt").onFirst().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Statistik: 1 / 1 bekannt (100%)")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Duplicate list
        composeRule.onNodeWithContentDescription("Duplizieren").performClick()
        composeRule.onNodeWithText("Duplizieren").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("$listName (Kopie)").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify copy/move overflow actions are exposed when > 1 list exists
        composeRule.onNodeWithContentDescription("Weitere Listenaktionen").performClick()
        composeRule.onNodeWithText("Wörter kopieren nach…").assertIsDisplayed()
        composeRule.onNodeWithText("Wörter verschieben nach…").assertIsDisplayed()
        Espresso.pressBack()

        // Delete duplicated list with confirmation dialog
        composeRule.onNodeWithContentDescription("Löschen").performClick()
        composeRule.onNodeWithText("Liste löschen?").assertIsDisplayed()
        composeRule.onNodeWithText("Löschen").performClick()

        // Delete original list with confirmation dialog
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(listName).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText(listName).onFirst().performClick()
        composeRule.onNodeWithContentDescription("Löschen").performClick()
        composeRule.onNodeWithText("Liste löschen?").assertIsDisplayed()
        composeRule.onNodeWithText("Löschen").performClick()
    }
}
