package com.example.hanzihoeren.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hanzihoeren.data.*
import com.example.hanzihoeren.logic.VocabularyViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabularyScreen(
    viewModel: VocabularyViewModel
) {
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val tab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val words by viewModel.words.collectAsStateWithLifecycle()
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val selectedListId by viewModel.selectedListId.collectAsStateWithLifecycle()
    val totalCount by viewModel.totalCount.collectAsStateWithLifecycle()
    val knownCount by viewModel.knownCount.collectAsStateWithLifecycle()

    var showCreateDialog by remember { mutableStateOf(false) }
    var showAddToListDialog by remember { mutableStateOf<WordEntity?>(null) }
    var newListText by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Vokabeln ($knownCount / $totalCount bekannt)") },
                actions = {
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Liste erstellen")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setSearchQuery,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Suche nach Hanzi, Pinyin, Bedeutung…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true
            )
            Spacer(Modifier.height(8.dp))

            ScrollableTabRow(
                selectedTabIndex = if (tab == 3) 3 else tab,
                edgePadding = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(selected = tab == 0, onClick = { viewModel.setSelectedTab(0); viewModel.setSelectedListId(null) }, text = { Text("Aktiv") })
                Tab(selected = tab == 1, onClick = { viewModel.setSelectedTab(1); viewModel.setSelectedListId(null) }, text = { Text("Bekannt") })
                Tab(selected = tab == 2, onClick = { viewModel.setSelectedTab(2); viewModel.setSelectedListId(null) }, text = { Text("Alle") })
                lists.forEach { list ->
                    Tab(
                        selected = tab == 3 && selectedListId == list.id,
                        onClick = { viewModel.setSelectedTab(3); viewModel.setSelectedListId(list.id) },
                        text = { Text(list.name) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(words, key = { it.id }) { word ->
                    WordItem(
                        word = word,
                        lists = lists,
                        onSpeak = { viewModel.speak(word.hanzi) },
                        onToggleStatus = {
                            val next = if (word.status == WordStatus.KNOWN) WordStatus.UNKNOWN else WordStatus.KNOWN
                            viewModel.setWordStatus(word.id, next)
                        },
                        onAddToList = { showAddToListDialog = word }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Neue Vokabelliste erstellen") },
            text = {
                OutlinedTextField(
                    value = newListText,
                    onValueChange = { newListText = it },
                    placeholder = { Text("z. B. HSK 2 / Favoriten") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newListText.isNotBlank()) {
                            viewModel.createList(newListText.trim())
                            newListText = ""
                            showCreateDialog = false
                        }
                    }
                ) { Text("Erstellen") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Abbrechen") }
            }
        )
    }

    showAddToListDialog?.let { word ->
        AlertDialog(
            onDismissRequest = { showAddToListDialog = null },
            title = { Text("Zu Liste hinzufügen: ${word.hanzi}") },
            text = {
                Column {
                    if (lists.isEmpty()) {
                        Text("Keine Listen vorhanden. Erstelle oben über das Plus eine neue Liste.")
                    } else {
                        lists.forEach { list ->
                            TextButton(
                                onClick = {
                                    viewModel.addWordToList(list.id, word.id)
                                    showAddToListDialog = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(list.name, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddToListDialog = null }) { Text("Schließen") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WordItem(
    word: WordEntity,
    lists: List<KnownListEntity>,
    onSpeak: () -> Unit,
    onToggleStatus: () -> Unit,
    onAddToList: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onSpeak,
                onLongClick = onAddToList
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = word.hanzi, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text(text = word.pinyin, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                }
                Spacer(Modifier.height(4.dp))
                Text(text = word.translation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onSpeak) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Aussprechen")
                }
                IconButton(onClick = onToggleStatus) {
                    Icon(
                        imageVector = if (word.status == WordStatus.KNOWN) Icons.Default.Check else Icons.Default.Add,
                        contentDescription = "Status umschalten",
                        tint = if (word.status == WordStatus.KNOWN) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}
