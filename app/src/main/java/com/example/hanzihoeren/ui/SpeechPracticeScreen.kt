/** TODO: Work-in-Progress - Pronunciation engine under active development */
package com.example.hanzihoeren.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hanzihoeren.data.KnownListEntity
import com.example.hanzihoeren.data.PronunciationStatEntity
import com.example.hanzihoeren.logic.SpeechPracticeItem
import com.example.hanzihoeren.logic.SpeechPracticeViewModel
import java.io.File

/**
 * Stateful pronunciation training screen (WIP). Requests `RECORD_AUDIO` permission lazily,
 * launches the document picker for custom reference audio import, and delegates rendering to the
 * stateless [SpeechPracticeContent] composable.
 */
@Composable
fun SpeechPracticeScreen(
    viewModel: SpeechPracticeViewModel
) {
    val context = LocalContext.current
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val selectedListId by viewModel.selectedListId.collectAsStateWithLifecycle()
    val practiceModeWord by viewModel.practiceModeWord.collectAsStateWithLifecycle()
    val practiceItems by viewModel.practiceItems.collectAsStateWithLifecycle()
    val currentIndex by viewModel.currentIndex.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val liveLevel by viewModel.liveLevel.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val lastResult by viewModel.lastResult.collectAsStateWithLifecycle()
    val pronunciationStats by viewModel.pronunciationStats.collectAsStateWithLifecycle()
    val hasCustomReference by viewModel.hasCustomReference.collectAsStateWithLifecycle()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    val currentItem = practiceItems.getOrNull(currentIndex)
    val referencePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = currentItem?.text
        if (uri != null && target != null) {
            viewModel.setCustomReference(target, uri)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val wavFile = remember { File(context.cacheDir, "speech_recording.wav") }

    SpeechPracticeContent(
        lists = lists,
        selectedListId = selectedListId,
        practiceModeWord = practiceModeWord,
        practiceItems = practiceItems,
        currentIndex = currentIndex,
        isRecording = isRecording,
        liveLevel = liveLevel,
        errorMessage = errorMessage,
        lastResult = lastResult,
        pronunciationStats = pronunciationStats,
        hasCustomReference = hasCustomReference,
        wavPath = wavFile.absolutePath,
        wavSizeBytes = if (wavFile.exists()) wavFile.length() else null,
        onSelectList = viewModel::setSelectedList,
        onSelectMode = viewModel::setPracticeMode,
        onToggleRecording = {
            if (hasPermission) {
                if (isRecording) viewModel.stopRecording() else viewModel.startRecording()
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onPlayRecording = viewModel::playRecording,
        onEvaluate = { item -> viewModel.evaluate(item.text, item.isSentence) },
        onPlayReference = { item -> viewModel.playReference(item.text) },
        onImportReference = { referencePicker.launch(arrayOf("audio/*")) },
        onResetReference = { item -> viewModel.resetCustomReference(item.text) },
        onNextItem = { viewModel.nextItem(practiceItems.size) },
        onClearError = viewModel::clearError
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeechPracticeContent(
    lists: List<KnownListEntity>,
    selectedListId: Long?,
    practiceModeWord: Boolean,
    practiceItems: List<SpeechPracticeItem>,
    currentIndex: Int,
    isRecording: Boolean,
    liveLevel: Float,
    errorMessage: String?,
    lastResult: SpeechPracticeViewModel.SpeechResult?,
    pronunciationStats: List<PronunciationStatEntity>,
    hasCustomReference: Boolean = false,
    wavPath: String = "",
    wavSizeBytes: Long? = null,
    onSelectList: (Long?) -> Unit,
    onSelectMode: (Boolean) -> Unit,
    onToggleRecording: () -> Unit,
    onPlayRecording: () -> Unit,
    onEvaluate: (SpeechPracticeItem) -> Unit,
    onPlayReference: (SpeechPracticeItem) -> Unit,
    onImportReference: () -> Unit = {},
    onResetReference: (SpeechPracticeItem) -> Unit = {},
    onNextItem: () -> Unit,
    onClearError: () -> Unit
) {
    val currentItem = practiceItems.getOrNull(currentIndex)
    val stat = pronunciationStats.firstOrNull { it.targetText == currentItem?.text }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Aussprache-Training (Sprechen)") }
            )
        },
        bottomBar = {
            if (currentItem != null) {
                Surface(
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onToggleRecording,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(if (isRecording) "Stopp" else "Aufnehmen", style = MaterialTheme.typography.bodyMedium)
                            }

                            OutlinedButton(
                                onClick = onPlayRecording,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Anhören", style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onEvaluate(currentItem) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Prüfen", style = MaterialTheme.typography.bodyMedium)
                            }

                            OutlinedButton(
                                onClick = { onPlayReference(currentItem) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Referenz", style = MaterialTheme.typography.bodyMedium)
                            }

                            Button(
                                onClick = onNextItem,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                Text("Nächstes", style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.size(4.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = selectedListId == null,
                        onClick = { onSelectList(null) },
                        label = { Text("Alle Bekannten") }
                    )
                }
                items(lists, key = { it.id }) { list ->
                    FilterChip(
                        selected = selectedListId == list.id,
                        onClick = { onSelectList(list.id) },
                        label = { Text(list.name) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = practiceModeWord,
                    onClick = { onSelectMode(true) },
                    label = { Text("Wort-Modus") }
                )
                FilterChip(
                    selected = !practiceModeWord,
                    onClick = { onSelectMode(false) },
                    label = { Text("Satz-Modus") }
                )
            }
            Text(
                text = if (practiceModeWord) "Einzelwörter · Aufnahme max. 8 s"
                else "n+0-Sätze · Aufnahme max. 15 s",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
            )
            Spacer(Modifier.height(16.dp))

            if (errorMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearError) {
                            Icon(Icons.Default.Clear, contentDescription = "Fehler schließen")
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (practiceItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (practiceModeWord) {
                            "Keine Vokabeln für das Aussprache-Training gefunden.\nMarkiere Wörter als „Bekannt“."
                        } else {
                            "Keine n+0-Sätze für das Aussprache-Training gefunden.\nÜbe zuerst weitere Wörter oder wähle eine andere Liste."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (currentItem != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${if (currentItem.isSentence) "Satz" else "Wort"} ${currentIndex + 1} von ${practiceItems.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = currentItem.text,
                            fontSize = if (currentItem.isSentence) 28.sp else 42.sp,
                            lineHeight = if (currentItem.isSentence) 38.sp else 50.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = currentItem.pinyin,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = currentItem.translation,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (stat != null && stat.attempts > 0) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Letzter Versuch: ${stat.lastScore} % · Ø ${stat.avgScore} % (${stat.attempts} Versuche)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (hasCustomReference) "Referenz: Eigene Audio" else "Referenz: TTS (Standard)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = onImportReference,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("Import", style = MaterialTheme.typography.labelMedium)
                                }
                                if (hasCustomReference) {
                                    TextButton(
                                        onClick = { onResetReference(currentItem) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text("Reset", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))

                if (isRecording) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Aufnahme läuft... Sprich jetzt deutlich ins Mikrofon.",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { liveLevel },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                if (lastResult != null) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (lastResult.finalScore >= 60) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Ergebnis: ${lastResult.finalScore} % Gesamt-Score",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Erkannt: \"${lastResult.recognizedText}\"",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Text-Ähnlichkeit (Levenshtein): ${lastResult.textScore}% · RMS-Energie (experimentell): ${lastResult.pitchScore}%",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                if (wavPath.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Diagnose: WAV-Datei im Cache",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Pfad: $wavPath\nGröße: ${if (wavSizeBytes != null) "$wavSizeBytes Bytes" else "Nicht vorhanden"}\nHinweis: Auswertung nutzt Live-SpeechRecognizer (experimentell).",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}
