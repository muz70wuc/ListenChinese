package com.example.hanzihoeren.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hanzihoeren.data.KnownListEntity
import com.example.hanzihoeren.logic.TestPracticeViewModel
import com.example.hanzihoeren.logic.TestQuestion
import kotlin.math.roundToInt

/**
 * Stateful quiz screen connecting [TestPracticeViewModel] to the stateless [TestPracticeContent].
 * Supports `1..N` weakness-weighted question counts across all known words or a selected list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestPracticeScreen(
    viewModel: TestPracticeViewModel
) {
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val selectedListId by viewModel.selectedListId.collectAsStateWithLifecycle()
    val targetQuestionCount by viewModel.targetQuestionCount.collectAsStateWithLifecycle()
    val availableCount by viewModel.availableCount.collectAsStateWithLifecycle()
    val questions by viewModel.questions.collectAsStateWithLifecycle()
    val currentIndex by viewModel.currentIndex.collectAsStateWithLifecycle()
    val selectedAnswer by viewModel.selectedAnswer.collectAsStateWithLifecycle()
    val correctCount by viewModel.correctCount.collectAsStateWithLifecycle()
    val isCompleted by viewModel.isCompleted.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    TestPracticeContent(
        lists = lists,
        selectedListId = selectedListId,
        targetQuestionCount = targetQuestionCount,
        availableCount = availableCount,
        questions = questions,
        currentIndex = currentIndex,
        selectedAnswer = selectedAnswer,
        correctCount = correctCount,
        isCompleted = isCompleted,
        errorMessage = errorMessage,
        onSelectList = viewModel::setSelectedList,
        onSetQuestionCount = viewModel::setQuestionCount,
        onReloadTest = viewModel::loadTest,
        onSelectAnswer = viewModel::selectAnswer,
        onNextQuestion = viewModel::nextQuestion,
        onClearError = viewModel::clearError,
        onSpeak = viewModel::speak
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestPracticeContent(
    lists: List<KnownListEntity>,
    selectedListId: Long?,
    targetQuestionCount: Int,
    availableCount: Int,
    questions: List<TestQuestion>,
    currentIndex: Int,
    selectedAnswer: Int?,
    correctCount: Int,
    isCompleted: Boolean,
    errorMessage: String?,
    onSelectList: (Long?) -> Unit,
    onSetQuestionCount: (Int, Boolean) -> Unit,
    onReloadTest: () -> Unit,
    onSelectAnswer: (Int) -> Unit,
    onNextQuestion: () -> Unit,
    onClearError: () -> Unit,
    onSpeak: (String) -> Unit
) {
    val currentQ = questions.getOrNull(currentIndex)
    val effectiveMax = maxOf(availableCount, questions.size)
    val effectiveCount = if (effectiveMax > 0) targetQuestionCount.coerceIn(1, effectiveMax) else 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            questions.isEmpty() && !isCompleted -> "Testen"
                            isCompleted -> "Test-Ergebnis"
                            else -> "Testen (${currentIndex + 1} / ${questions.size})"
                        }
                    )
                }
            )
        },
        bottomBar = {
            if (!isCompleted && currentQ != null && selectedAnswer != null) {
                Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onNextQuestion,
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(16.dp)
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        Text(
                            if (currentIndex + 1 < questions.size) "Nächste Frage" else "Ergebnis anzeigen",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.size(8.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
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
            Spacer(Modifier.height(12.dp))

            if (effectiveMax > 0) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Fragen: $effectiveCount / $effectiveMax",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.testTag("test_count_label")
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedIconButton(
                                    onClick = { onSetQuestionCount((effectiveCount - 1).coerceAtLeast(1), true) },
                                    enabled = effectiveCount > 1,
                                    modifier = Modifier.size(36.dp).testTag("test_count_dec")
                                ) {
                                    Text("−", style = MaterialTheme.typography.titleMedium)
                                }
                                OutlinedIconButton(
                                    onClick = { onSetQuestionCount((effectiveCount + 1).coerceAtMost(effectiveMax), true) },
                                    enabled = effectiveCount < effectiveMax,
                                    modifier = Modifier.size(36.dp).testTag("test_count_inc")
                                ) {
                                    Text("+", style = MaterialTheme.typography.titleMedium)
                                }
                                TextButton(
                                    onClick = { onSetQuestionCount(effectiveMax, true) },
                                    enabled = effectiveCount != effectiveMax,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("Alle ($effectiveMax)")
                                }
                            }
                        }
                        if (effectiveMax > 1) {
                            Slider(
                                value = effectiveCount.toFloat(),
                                // Defer DB reload until drag ends to avoid querying Room on every slider tick.
                                onValueChange = { onSetQuestionCount(it.roundToInt().coerceIn(1, effectiveMax), false) },
                                onValueChangeFinished = onReloadTest,
                                valueRange = 1f..effectiveMax.toFloat(),
                                steps = (effectiveMax - 2).coerceAtLeast(0).coerceAtMost(48),
                                modifier = Modifier.fillMaxWidth().testTag("test_count_slider")
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (errorMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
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
                Spacer(Modifier.height(12.dp))
            }

            if (questions.isEmpty() && !isCompleted) {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Keine bekannten Vokabeln im ausgewählten Scope.\nMarkiere Vokabeln als „Bekannt“.",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (isCompleted) {
                Spacer(Modifier.height(20.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Test beendet!",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "$correctCount von ${questions.size} richtig beantwortet",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(24.dp))
                        Button(
                            onClick = onReloadTest,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Neuen Test starten")
                        }
                    }
                }
            } else if (currentQ != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = currentQ.prompt,
                            fontSize = 48.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        IconButton(onClick = { onSpeak(currentQ.prompt) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Aussprechen")
                        }
                        Text(
                            text = currentQ.pinyin,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))

                currentQ.options.forEachIndexed { index, option ->
                    val isSelected = selectedAnswer == index
                    val isCorrect = index == currentQ.correctOptionIndex
                    val containerColor = when {
                        selectedAnswer == null -> MaterialTheme.colorScheme.surfaceContainerLow
                        isCorrect -> MaterialTheme.colorScheme.primaryContainer
                        isSelected -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    }

                    OutlinedButton(
                        onClick = { onSelectAnswer(index) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = containerColor),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}
