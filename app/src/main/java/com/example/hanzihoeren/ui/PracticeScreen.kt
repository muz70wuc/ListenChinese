package com.example.hanzihoeren.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hanzihoeren.data.*
import com.example.hanzihoeren.logic.PracticeUiState
import com.example.hanzihoeren.logic.PracticeViewModel
import com.example.hanzihoeren.logic.audio.TtsManager
import com.example.hanzihoeren.logic.WordChip
import kotlinx.coroutines.flow.Flow

/**
 * Main listening practice screen supporting `n+0` / `n+1` mode selection, optional list filtering,
 * blind audio playback with adjustable speed, and per-word self-evaluation after reveal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeScreen(
    viewModel: PracticeViewModel,
    statusCounts: Flow<List<StatusCount>>
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ttsStatus by viewModel.ttsStatus.collectAsStateWithLifecycle()
    val speaking by viewModel.speaking.collectAsStateWithLifecycle()
    val counts by statusCounts.collectAsStateWithLifecycle(initialValue = emptyList())
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val selectedListId by viewModel.selectedListId.collectAsStateWithLifecycle()

    val sentenceId = when (val s = state) {
        is PracticeUiState.Blind -> s.sentenceId
        is PracticeUiState.Revealed -> s.sentenceId
        else -> -1L
    }
    var guess by rememberSaveable(sentenceId) { mutableStateOf("") }

    Scaffold(
        bottomBar = {
            val revealed = state as? PracticeUiState.Revealed
            if (revealed != null) {
                val missedCount = revealed.missedWordIds.size
                Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = viewModel::submitAndNext,
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        Icon(
                            imageVector = if (missedCount == 0) Icons.Default.Check
                            else Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = if (missedCount == 0) "Alles gewusst / Weiter"
                            else "Weiter ($missedCount nicht verstanden)",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Header(
                mode = state.mode,
                counts = counts,
                lists = lists,
                selectedListId = selectedListId,
                onModeChange = viewModel::setMode,
                onSelectList = viewModel::setSelectedList
            )
            Spacer(Modifier.height(12.dp))

            if (ttsStatus is TtsManager.Status.Unavailable) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = (ttsStatus as TtsManager.Status.Unavailable).reason,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            when (val s = state) {
                is PracticeUiState.Loading -> CenterBox { CircularProgressIndicator() }

                is PracticeUiState.Empty -> CenterBox {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Keine passenden Sätze",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (s.mode == PracticeMode.N_PLUS_0)
                                "Für n+0 muss ein Satz nur bekannte bzw. lernende Wörter enthalten. " +
                                    "Wechsle zu n+1, um neue Wörter einzuführen."
                            else
                                "Es gibt keine Sätze mit genau einem unbekannten Wort.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is PracticeUiState.Blind -> BlindContent(
                    state = s,
                    speaking = speaking,
                    guess = guess,
                    onGuessChange = { guess = it },
                    onPlay = viewModel::replay,
                    onSpeedChange = viewModel::setSpeed,
                    onReveal = viewModel::reveal,
                    onSkip = viewModel::skip
                )

                is PracticeUiState.Revealed -> RevealedContent(
                    state = s,
                    guess = guess,
                    onReplay = viewModel::replay,
                    onToggleMissed = viewModel::toggleMissed,
                    onLearn = viewModel::markWordAsLearning
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Header(
    mode: PracticeMode,
    counts: List<StatusCount>,
    lists: List<KnownListEntity>,
    selectedListId: Long?,
    onModeChange: (PracticeMode) -> Unit,
    onSelectList: (Long?) -> Unit
) {
    val learning = counts.firstOrNull { it.status == WordStatus.LEARNING }?.count ?: 0
    val known = counts.firstOrNull { it.status == WordStatus.KNOWN }?.count ?: 0
    val options = listOf(
        PracticeMode.N_PLUS_0 to "n+0 (Intensiv)",
        PracticeMode.N_PLUS_1 to "n+1 (Erweitern)"
    )

    Column(modifier = Modifier.padding(top = 8.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (m, label) ->
                SegmentedButton(
                    selected = mode == m,
                    onClick = { onModeChange(m) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size)
                ) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(label = "Lernend", value = learning)
            StatusPill(label = "Bekannt", value = known)
        }
        if (lists.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedListId == null,
                        onClick = { onSelectList(null) },
                        label = { Text("Alle (Allgemein)") }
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
        }
    }
}

@Composable
private fun StatusPill(label: String, value: Int) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Text(
            text = "$label: $value",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CenterBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BlindContent(
    state: PracticeUiState.Blind,
    speaking: Boolean,
    guess: String,
    onGuessChange: (String) -> Unit,
    onPlay: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onReveal: () -> Unit,
    onSkip: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Hör genau zu und übersetze im Kopf.",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))

        FilledIconButton(
            onClick = onPlay,
            modifier = Modifier.size(128.dp)
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Satz vorlesen",
                modifier = Modifier.size(72.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (speaking) "Spricht …" else "Tippen zum (erneut) Abspielen",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "${state.charCount} Zeichen · ${state.wordCount} Wörter",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Spacer(Modifier.height(20.dp))

        val speeds = listOf(1.0f to "1.0x", 0.75f to "0.75x", 0.5f to "0.5x")
        SingleChoiceSegmentedButtonRow {
            speeds.forEachIndexed { index, (rate, label) ->
                SegmentedButton(
                    selected = state.speechRate == rate,
                    onClick = { onSpeedChange(rate) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = speeds.size)
                ) { Text(label) }
            }
        }
        Spacer(Modifier.height(24.dp))

        OutlinedTextField(
            value = guess,
            onValueChange = onGuessChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Deine Übersetzung (optional)") },
            minLines = 2,
            maxLines = 4
        )
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = onReveal,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text("Aufdecken", style = MaterialTheme.typography.titleMedium)
        }
        TextButton(onClick = onSkip) { Text("Überspringen") }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RevealedContent(
    state: PracticeUiState.Revealed,
    guess: String,
    onReplay: () -> Unit,
    onToggleMissed: (Long) -> Unit,
    onLearn: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = state.hanzi,
                    fontSize = 32.sp,
                    lineHeight = 42.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = state.pinyin,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                Text(
                    text = state.translation,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (guess.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Deine Übersetzung",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = guess,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onReplay) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.size(6.dp))
                    Text("Nochmal hören")
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = "Tippe auf Wörter, die du nicht herausgehört hast:",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.chips.forEach { chip ->
                WordChipItem(
                    chip = chip,
                    missed = chip.id in state.missedWordIds,
                    onToggle = { onToggleMissed(chip.id) },
                    onLearn = { onLearn(chip.id) }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun WordChipItem(
    chip: WordChip,
    missed: Boolean,
    onToggle: () -> Unit,
    onLearn: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val isUnknown = chip.status == WordStatus.UNKNOWN

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FilterChip(
            selected = missed,
            onClick = onToggle,
            label = {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(
                        text = chip.hanzi,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = chip.pinyin,
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = chip.translation,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 160.dp)
                    )
                }
            },
            leadingIcon = if (missed) {
                { Icon(Icons.Default.Close, contentDescription = "Nicht rausgehört") }
            } else null,
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = scheme.errorContainer,
                selectedLabelColor = scheme.onErrorContainer,
                selectedLeadingIconColor = scheme.onErrorContainer
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = missed,
                borderColor = if (isUnknown) scheme.tertiary else scheme.outlineVariant,
                selectedBorderColor = scheme.error
            )
        )
        if (isUnknown) {
            FilledTonalButton(
                onClick = onLearn,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.size(4.dp))
                Text("Merken (LEARNING)", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
