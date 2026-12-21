package com.example.hanzihoeren.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
    var showRenameDialog by remember { mutableStateOf<KnownListEntity?>(null) }
    var showAddToListDialog by remember { mutableStateOf<WordEntity?>(null) }
    var newListText by remember { mutableStateOf("") }
    var renameListText by remember { mutableStateOf("") }

    val activeList = lists.firstOrNull { it.id == selectedListId }
    val customListIndex = lists.indexOfFirst { it.id == selectedListId }
    val totalTabs = maxOf(1, 2 + lists.size)
    val selectedTabIndex = when {
        selectedListId != null && customListIndex >= 0 -> (2 + customListIndex).coerceIn(0, totalTabs - 1)
        tab in 0..1 -> tab.coerceIn(0, totalTabs - 1)
        else -> 0
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Vokabeln ($knownCount / $totalCount bekannt)") },
                actions = {
                    if (activeList != null) {
                        IconButton(onClick = {
                            renameListText = activeList.name
                            showRenameDialog = activeList
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = "Liste umbenennen")
                        }
                        IconButton(onClick = {
                            viewModel.deleteList(activeList.id)
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Liste löschen", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Neue Liste erstellen")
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
                selectedTabIndex = selectedTabIndex,
                edgePadding = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = { viewModel.setSelectedTab(0); viewModel.setSelectedListId(null) },
                    text = { Text("Alle") }
                )
                Tab(
                    selected = selectedTabIndex == 1,
                    onClick = { viewModel.setSelectedTab(1); viewModel.setSelectedListId(null) },
                    text = { Text("Bekannt") }
                )
                lists.forEachIndexed { index, list ->
                    val tabIdx = 2 + index
                    Tab(
                        selected = selectedTabIndex == tabIdx,
                        onClick = { viewModel.setSelectedListId(list.id); viewModel.setSelectedTab(2) },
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
                    placeholder = { Text("z. B. Meine Favoriten") },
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

    showRenameDialog?.let { list ->
        AlertDialog(
            onDismissRequest = { showRenameDialog = null },
            title = { Text("Liste umbenennen") },
            text = {
                OutlinedTextField(
                    value = renameListText,
                    onValueChange = { renameListText = it },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (renameListText.isNotBlank()) {
                            viewModel.renameList(list.id, renameListText.trim())
                            showRenameDialog = null
                        }
                    }
                ) { Text("Speichern") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = null }) { Text("Abbrechen") }
            }
        )
    }

    showAddToListDialog?.let { word ->
        var wordListIds by remember(word.id) { mutableStateOf<Set<Long>>(emptySet()) }
        LaunchedEffect(word.id) {
            viewModel.getWordListIds(word.id) { ids ->
                wordListIds = ids.toSet()
            }
        }

        AlertDialog(
            onDismissRequest = { showAddToListDialog = null },
            title = { Text("In Listen verwalten: ${word.hanzi}") },
            text = {
                Column {
                    if (lists.isEmpty()) {
                        Text("Keine benutzerdefinierten Listen vorhanden. Erstelle oben über das „+“ eine neue Liste.")
                    } else {
                        lists.forEach { list ->
                            val isChecked = list.id in wordListIds
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        wordListIds = if (checked) wordListIds + list.id else wordListIds - list.id
                                    }
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(text = list.name, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateWordLists(word.id, wordListIds)
                        showAddToListDialog = null
                    }
                ) { Text("Speichern") }
            },
            dismissButton = {
                TextButton(onClick = { showAddToListDialog = null }) { Text("Abbrechen") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WordItem(
    word: WordEntity,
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
                IconButton(onClick = onAddToList) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = "In Listen verwalten")
                }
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
