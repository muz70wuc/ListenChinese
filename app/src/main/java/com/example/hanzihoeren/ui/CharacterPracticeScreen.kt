package com.example.hanzihoeren.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke as CanvasStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hanzihoeren.data.CharacterStatEntity
import com.example.hanzihoeren.data.KnownListEntity
import com.example.hanzihoeren.logic.CharacterPracticeItem
import com.example.hanzihoeren.logic.CharacterPracticeViewModel
import com.example.hanzihoeren.logic.analysis.Stroke

/**
 * Stateful entry point for the Tianzige handwriting trainer. Connects [CharacterPracticeViewModel]
 * state flows to the stateless [CharacterPracticeContent] canvas UI.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharacterPracticeScreen(
    viewModel: CharacterPracticeViewModel
) {
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val selectedListId by viewModel.selectedListId.collectAsStateWithLifecycle()
    val practiceItems by viewModel.practiceItems.collectAsStateWithLifecycle()
    val currentIndex by viewModel.currentIndex.collectAsStateWithLifecycle()
    val lastScore by viewModel.lastScore.collectAsStateWithLifecycle()
    val showGuideTemplate by viewModel.showGuideTemplate.collectAsStateWithLifecycle()

    CharacterPracticeContent(
        lists = lists,
        selectedListId = selectedListId,
        practiceItems = practiceItems,
        currentIndex = currentIndex,
        lastScore = lastScore,
        showGuideTemplate = showGuideTemplate,
        onToggleGuideTemplate = viewModel::toggleGuideTemplate,
        onSelectSet = viewModel::setSelectedList,
        onSubmitDrawing = viewModel::submitDrawing,
        onNextItem = { viewModel.nextItem(practiceItems.size) },
        onSpeak = viewModel::speak
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharacterPracticeContent(
    lists: List<KnownListEntity>,
    selectedListId: Long?,
    practiceItems: List<CharacterPracticeItem>,
    currentIndex: Int,
    lastScore: Int?,
    showGuideTemplate: Boolean,
    onToggleGuideTemplate: () -> Unit,
    onSelectSet: (Long?) -> Unit,
    onSubmitDrawing: (List<Stroke>, String) -> Unit,
    onNextItem: () -> Unit,
    onSpeak: (String) -> Unit
) {
    val currentItem = practiceItems.getOrNull(currentIndex)

    var currentStroke by remember { mutableStateOf(listOf<Offset>()) }
    var strokes by remember { mutableStateOf(listOf<Stroke>()) }

    // Include selectedListId so strokes also clear when switching lists while already on index 0.
    LaunchedEffect(currentIndex, selectedListId) {
        currentStroke = emptyList()
        strokes = emptyList()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Schreiben (Tianzige)") },
                actions = {
                    FilterChip(
                        selected = showGuideTemplate,
                        onClick = onToggleGuideTemplate,
                        label = { Text("Vorlage") },
                        leadingIcon = {
                            if (showGuideTemplate) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    )
                }
            )
        },
        bottomBar = {
            if (currentItem != null) {
                Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                strokes = emptyList()
                                currentStroke = emptyList()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = null)
                            Spacer(Modifier.size(4.dp))
                            Text("Löschen")
                        }

                        Button(
                            onClick = {
                                val sList: List<Stroke> = strokes + if (currentStroke.isNotEmpty()) listOf(Stroke(currentStroke)) else emptyList()
                                onSubmitDrawing(sList, currentItem.character)
                                strokes = sList
                                currentStroke = emptyList()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Prüfen")
                        }

                        Button(
                            onClick = onNextItem,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Nächstes")
                            Spacer(Modifier.size(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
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
                        onClick = { onSelectSet(null) },
                        label = { Text("Alle Bekannten") }
                    )
                }
                items(lists, key = { it.id }) { list ->
                    FilterChip(
                        selected = selectedListId == list.id,
                        onClick = { onSelectSet(list.id) },
                        label = { Text(list.name) }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            if (practiceItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Keine Zeichen für das Schreiben-Training gefunden.\nMarkiere Vokabeln als „Bekannt“.",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge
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
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = currentItem.character,
                                fontSize = 48.sp,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { onSpeak(currentItem.character) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Aussprechen")
                            }
                        }
                        Text(
                            text = "${currentItem.pinyin} · ${currentItem.translation}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (currentItem.stat != null && currentItem.stat.attempts > 0) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Ø ${currentItem.stat.avgScore} % (${currentItem.stat.attempts} Versuche)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))

                Box(
                    modifier = Modifier
                        .size(300.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    currentStroke = listOf(offset)
                                },
                                onDrag = { change, _ ->
                                    currentStroke = currentStroke + change.position
                                },
                                onDragEnd = {
                                    if (currentStroke.isNotEmpty()) {
                                        strokes = strokes + Stroke(currentStroke)
                                        currentStroke = emptyList()
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val lineColor = MaterialTheme.colorScheme.outlineVariant
                    val primaryColor = MaterialTheme.colorScheme.primary

                    if (showGuideTemplate) {
                        Text(
                            text = currentItem.character,
                            fontSize = 200.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.LightGray.copy(alpha = 0.35f),
                            textAlign = TextAlign.Center
                        )
                    }

                    Canvas(modifier = Modifier.matchParentSize()) {
                        val w = size.width
                        val h = size.height

                        drawRect(color = lineColor, style = CanvasStroke(width = 4f))

                        drawLine(
                            color = lineColor,
                            start = Offset(w / 2f, 0f),
                            end = Offset(w / 2f, h),
                            strokeWidth = 2f,
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                        )
                        drawLine(
                            color = lineColor,
                            start = Offset(0f, h / 2f),
                            end = Offset(w, h / 2f),
                            strokeWidth = 2f,
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                        )
                        drawLine(
                            color = lineColor,
                            start = Offset(0f, 0f),
                            end = Offset(w, h),
                            strokeWidth = 1.5f,
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        )
                        drawLine(
                            color = lineColor,
                            start = Offset(w, 0f),
                            end = Offset(0f, h),
                            strokeWidth = 1.5f,
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        )

                        for (stroke in strokes) {
                            if (stroke.points.size > 1) {
                                for (i in 0 until stroke.points.size - 1) {
                                    drawLine(
                                        color = primaryColor,
                                        start = stroke.points[i],
                                        end = stroke.points[i + 1],
                                        strokeWidth = 10f,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }

                        if (currentStroke.size > 1) {
                            for (i in 0 until currentStroke.size - 1) {
                                drawLine(
                                    color = primaryColor,
                                    start = currentStroke[i],
                                    end = currentStroke[i + 1],
                                    strokeWidth = 10f,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }

                if (lastScore != null) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Ergebnis: $lastScore %",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (lastScore >= 60) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Preview(name = "Character Practice Screen - Light")
@Composable
private fun CharacterPracticeScreenPreview() {
    MaterialTheme {
        CharacterPracticeContent(
            lists = listOf(
                KnownListEntity(id = 1L, name = "HSK 1"),
                KnownListEntity(id = 2L, name = "HSK 2")
            ),
            selectedListId = 1L,
            practiceItems = listOf(
                CharacterPracticeItem(
                    character = "好",
                    pinyin = "hǎo",
                    translation = "gut / gut sein",
                    stat = CharacterStatEntity(
                        character = "好",
                        attempts = 5,
                        totalScoreSum = 425,
                        lastScore = 85
                    )
                ),
                CharacterPracticeItem(
                    character = "人",
                    pinyin = "rén",
                    translation = "Mensch / Person",
                    stat = null
                )
            ),
            currentIndex = 0,
            lastScore = 85,
            showGuideTemplate = true,
            onToggleGuideTemplate = {},
            onSelectSet = {},
            onSubmitDrawing = { _, _ -> },
            onNextItem = {},
            onSpeak = {}
        )
    }
}

@Preview(name = "Character Practice Screen - Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CharacterPracticeScreenDarkPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        CharacterPracticeContent(
            lists = listOf(
                KnownListEntity(id = 1L, name = "HSK 1"),
                KnownListEntity(id = 2L, name = "HSK 2")
            ),
            selectedListId = 1L,
            practiceItems = listOf(
                CharacterPracticeItem(
                    character = "好",
                    pinyin = "hǎo",
                    translation = "gut / gut sein",
                    stat = CharacterStatEntity(
                        character = "好",
                        attempts = 5,
                        totalScoreSum = 425,
                        lastScore = 85
                    )
                )
            ),
            currentIndex = 0,
            lastScore = 85,
            showGuideTemplate = true,
            onToggleGuideTemplate = {},
            onSelectSet = {},
            onSubmitDrawing = { _, _ -> },
            onNextItem = {},
            onSpeak = {}
        )
    }
}

@Preview(name = "Character Practice Screen - Empty State")
@Composable
private fun CharacterPracticeScreenEmptyPreview() {
    MaterialTheme {
        CharacterPracticeContent(
            lists = emptyList(),
            selectedListId = null,
            practiceItems = emptyList(),
            currentIndex = 0,
            lastScore = null,
            showGuideTemplate = true,
            onToggleGuideTemplate = {},
            onSelectSet = {},
            onSubmitDrawing = { _, _ -> },
            onNextItem = {},
            onSpeak = {}
        )
    }
}
