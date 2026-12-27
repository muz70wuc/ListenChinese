// MainActivity.kt
package com.example.hanzihoeren

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hanzihoeren.data.AppDatabase
import com.example.hanzihoeren.logic.CharacterPracticeViewModel
import com.example.hanzihoeren.logic.PracticeViewModel
import com.example.hanzihoeren.logic.SpeechPracticeViewModel
import com.example.hanzihoeren.logic.TestPracticeViewModel
import com.example.hanzihoeren.logic.VocabularyViewModel
import com.example.hanzihoeren.ui.CharacterPracticeScreen
import com.example.hanzihoeren.ui.PracticeScreen
import com.example.hanzihoeren.ui.SpeechPracticeScreen
import com.example.hanzihoeren.ui.TestPracticeScreen
import com.example.hanzihoeren.ui.VocabularyScreen

/**
 * Single-activity Compose host for ListenChinese. Owns the five feature ViewModels and renders
 * a persistent Material 3 bottom navigation bar across `Üben`, `Vokabeln`, `Schreiben`,
 * `Testen`, and `Sprechen`.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val statusCounts = AppDatabase.getInstance(applicationContext)
            .wordDao()
            .observeStatusCounts()

        setContent {
            HanziTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    var currentTab by rememberSaveable { mutableIntStateOf(0) }
                    val practiceVm: PracticeViewModel = viewModel(
                        factory = PracticeViewModel.factory(applicationContext)
                    )
                    val vocabVm: VocabularyViewModel = viewModel(
                        factory = VocabularyViewModel.factory(applicationContext)
                    )
                    val charVm: CharacterPracticeViewModel = viewModel(
                        factory = CharacterPracticeViewModel.factory(applicationContext)
                    )
                    val testVm: TestPracticeViewModel = viewModel(
                        factory = TestPracticeViewModel.factory(applicationContext)
                    )
                    val speechVm: SpeechPracticeViewModel = viewModel(
                        factory = SpeechPracticeViewModel.factory(applicationContext)
                    )

                    Scaffold(
                        bottomBar = {
                            NavigationBar {
                                NavigationBarItem(
                                    icon = { Icon(Icons.Default.PlayArrow, contentDescription = "Üben") },
                                    label = { Text("Üben") },
                                    selected = currentTab == 0,
                                    onClick = { currentTab = 0 }
                                )
                                NavigationBarItem(
                                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Vokabeln") },
                                    label = { Text("Vokabeln") },
                                    selected = currentTab == 1,
                                    onClick = { currentTab = 1 }
                                )
                                NavigationBarItem(
                                    icon = { Icon(Icons.Default.Create, contentDescription = "Schreiben") },
                                    label = { Text("Schreiben") },
                                    selected = currentTab == 2,
                                    onClick = { currentTab = 2 }
                                )
                                NavigationBarItem(
                                    icon = { Icon(Icons.Default.CheckCircle, contentDescription = "Testen") },
                                    label = { Text("Testen") },
                                    selected = currentTab == 3,
                                    onClick = { currentTab = 3 }
                                )
                                NavigationBarItem(
                                    icon = { Icon(Icons.Default.Person, contentDescription = "Sprechen") },
                                    label = { Text("Sprechen") },
                                    selected = currentTab == 4,
                                    onClick = { currentTab = 4 }
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                            when (currentTab) {
                                0 -> PracticeScreen(viewModel = practiceVm, statusCounts = statusCounts)
                                1 -> VocabularyScreen(viewModel = vocabVm)
                                2 -> CharacterPracticeScreen(viewModel = charVm)
                                3 -> TestPracticeScreen(viewModel = testVm)
                                else -> SpeechPracticeScreen(viewModel = speechVm)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HanziTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
