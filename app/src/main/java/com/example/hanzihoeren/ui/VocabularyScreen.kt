package com.example.hanzihoeren.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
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

/**
 * Vocabulary management screen with `Alle | Bekannt | Listen` tabs, live search, `+` quick
 * list assignment (plus multi-select batch save), copy/move list actions, and exact per-list
 * progress bars powered by database aggregate counts.
 */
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
    val activeListTotalCount by viewModel.activeListTotalCount.collectAsStateWithLifecycle()
    val activeListKnownCount by viewModel.activeListKnownCount.collectAsStateWithLifecycle()

    var showCreateDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf<KnownListEntity?>(null) }
    var showDuplicateDialog by remember { mutableStateOf<KnownListEntity?>(null) }
    var showDeleteDialog by remember { mutableStateOf<KnownListEntity?>(null) }
    var showCopyDialog by remember { mutableStateOf<KnownListEntity?>(null) }
    var showMoveDialog by remember { mutableStateOf<KnownListEntity?>(null) }
    var showListActionsMenu by remember { mutableStateOf(false) }
    var newListText by remember { mutableStateOf("") }
    var renameListText by remember { mutableStateOf("") }
    var duplicateListText by remember { mutableStateOf("") }

    val activeList = lists.firstOrNull { it.id == selectedListId }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Vokabeln ($knownCount / $totalCount bekannt)") },
                actions = {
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

            TabRow(selectedTabIndex = tab, modifier = Modifier.fillMaxWidth()) {
                Tab(
                    selected = tab == 0,
                    onClick = { viewModel.setSelectedTab(0); viewModel.setSelectedListId(null) },
                    text = { Text("Alle") }
                )
                Tab(
                    selected = tab == 1,
                    onClick = { viewModel.setSelectedTab(1); viewModel.setSelectedListId(null) },
                    text = { Text("Bekannt") }
                )
                Tab(
                    selected = tab == 2,
                    onClick = {
                        viewModel.setSelectedTab(2)
                        if (selectedListId == null && lists.isNotEmpty()) {
                            viewModel.setSelectedListId(lists.first().id)
                        }
                    },
                    text = { Text("Listen") }
                )
            }
            Spacer(Modifier.height(8.dp))

            if (tab == 2) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (lists.isEmpty()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Keine eigenen Listen vorhanden.",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = { showCreateDialog = true }) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Erste Liste erstellen (z. B. HSK1)")
                                }
                            }
                        }
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(lists, key = { it.id }) { list ->
                                val isSelected = list.id == selectedListId
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.setSelectedListId(list.id) },
                                    label = { Text(list.name) }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))

                        if (activeList != null) {
                            // Use exact Room COUNT(*) flows instead of `words`, which is capped at 150 rows and filtered by search.
                            val knownWordsInList = activeListKnownCount
                            val totalWordsInList = activeListTotalCount
                            val knownRatio = if (totalWordsInList > 0) {
                                (knownWordsInList.toFloat() / totalWordsInList).coerceIn(0f, 1f)
                            } else 0f

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = activeList.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "Statistik: $knownWordsInList / $totalWordsInList bekannt (${(knownRatio * 100).toInt()}%)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.tertiary
                                            )
                                        }

                                        Row {
                                            IconButton(onClick = {
                                                duplicateListText = "${activeList.name} (Kopie)"
                                                showDuplicateDialog = activeList
                                            }) {
                                                Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Duplizieren")
                                            }
                                            IconButton(onClick = {
                                                renameListText = activeList.name
                                                showRenameDialog = activeList
                                            }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Umbenennen")
                                            }
                                            Box {
                                                IconButton(onClick = { showListActionsMenu = true }) {
                                                    Icon(Icons.Default.MoreVert, contentDescription = "Weitere Listenaktionen")
                                                }
                                                DropdownMenu(
                                                    expanded = showListActionsMenu,
                                                    onDismissRequest = { showListActionsMenu = false }
                                                ) {
                                                    val hasOtherLists = lists.size > 1
                                                    DropdownMenuItem(
                                                        text = { Text("Wörter kopieren nach…") },
                                                        enabled = hasOtherLists,
                                                        onClick = {
                                                            showListActionsMenu = false
                                                            showCopyDialog = activeList
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Wörter verschieben nach…") },
                                                        enabled = hasOtherLists,
                                                        onClick = {
                                                            showListActionsMenu = false
                                                            showMoveDialog = activeList
                                                        }
                                                    )
                                                }
                                            }
                                            IconButton(onClick = {
                                                showDeleteDialog = activeList
                                            }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Löschen", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = { knownRatio },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }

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
                        onUpdateWordLists = { selectedIds ->
                            viewModel.updateWordLists(word.id, selectedIds)
                        },
                        viewModel = viewModel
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
                    placeholder = { Text("z. B. HSK1, HSK2, Prüfung") },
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

    showDuplicateDialog?.let { list ->
        AlertDialog(
            onDismissRequest = { showDuplicateDialog = null },
            title = { Text("Liste duplizieren: ${list.name}") },
            text = {
                OutlinedTextField(
                    value = duplicateListText,
                    onValueChange = { duplicateListText = it },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (duplicateListText.isNotBlank()) {
                            viewModel.duplicateList(list.id, duplicateListText.trim())
                            showDuplicateDialog = null
                        }
                    }
                ) { Text("Duplizieren") }
            },
            dismissButton = {
                TextButton(onClick = { showDuplicateDialog = null }) { Text("Abbrechen") }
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

    showCopyDialog?.let { source ->
        TargetListPickerDialog(
            title = "Wörter kopieren aus „${source.name}“",
            description = "Kopiert alle Wörter in die gewählte Zielliste. Die Quellliste bleibt unverändert.",
            targets = lists.filter { it.id != source.id },
            confirmLabel = "Kopieren",
            onConfirm = { target ->
                viewModel.copyWordsBetweenLists(source.id, target.id)
                showCopyDialog = null
            },
            onDismiss = { showCopyDialog = null }
        )
    }

    showMoveDialog?.let { source ->
        TargetListPickerDialog(
            title = "Wörter verschieben aus „${source.name}“",
            description = "Überträgt alle Wörter in die Zielliste und leert die Quellliste. Der Status bleibt „Bekannt“, da die Wörter in der Zielliste verbleiben.",
            targets = lists.filter { it.id != source.id },
            confirmLabel = "Verschieben",
            onConfirm = { target ->
                viewModel.moveWordsBetweenLists(source.id, target.id)
                showMoveDialog = null
            },
            onDismiss = { showMoveDialog = null }
        )
    }

    showDeleteDialog?.let { list ->
        AlertDialog(
            onDismissRequest = { showDeleteDialog = null },
            title = { Text("Liste löschen?") },
            text = { Text("Möchtest du „${list.name}“ wirklich löschen? Wörter, die in keiner anderen Liste liegen, fallen wieder auf „Unbekannt“ zurück.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteList(list.id)
                        showDeleteDialog = null
                    }
                ) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = null }) { Text("Abbrechen") }
            }
        )
    }
}

@Composable
private fun TargetListPickerDialog(
    title: String,
    description: String,
    targets: List<KnownListEntity>,
    confirmLabel: String,
    onConfirm: (KnownListEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedId by remember(targets) { mutableStateOf(targets.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(description, style = MaterialTheme.typography.bodySmall)
                targets.forEach { target ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedId == target.id,
                            onClick = { selectedId = target.id }
                        )
                        Text(target.name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedId != null,
                onClick = {
                    val chosen = targets.firstOrNull { it.id == selectedId } ?: return@TextButton
                    onConfirm(chosen)
                }
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WordItem(
    word: WordEntity,
    lists: List<KnownListEntity>,
    onSpeak: () -> Unit,
    onToggleStatus: () -> Unit,
    onUpdateWordLists: (Set<Long>) -> Unit,
    viewModel: VocabularyViewModel
) {
    var showMenu by remember { mutableStateOf(false) }
    var showBatchDialog by remember { mutableStateOf(false) }
    var wordListIds by remember(word.id) { mutableStateOf<Set<Long>>(emptySet()) }

    LaunchedEffect(showMenu, showBatchDialog) {
        if (showMenu || showBatchDialog) {
            viewModel.getWordListIds(word.id) { ids ->
                wordListIds = ids.toSet()
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onSpeak,
                onLongClick = { showMenu = true }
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
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.Add, contentDescription = "In Listen verwalten")
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        if (lists.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Keine Listen vorhanden") },
                                onClick = { showMenu = false }
                            )
                        } else {
                            lists.forEach { list ->
                                val inList = list.id in wordListIds
                                DropdownMenuItem(
                                    text = { Text(list.name) },
                                    trailingIcon = {
                                        if (inList) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    },
                                    onClick = {
                                        val updated = if (inList) wordListIds - list.id else wordListIds + list.id
                                        wordListIds = updated
                                        onUpdateWordLists(updated)
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Mehrfachauswahl…") },
                                onClick = {
                                    showMenu = false
                                    showBatchDialog = true
                                }
                            )
                        }
                    }
                }

                IconButton(onClick = onSpeak) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Aussprechen")
                }

                val isKnown = word.status == WordStatus.KNOWN
                val statusLabel = when (word.status) {
                    WordStatus.KNOWN -> "Bekannt"
                    WordStatus.LEARNING -> "Lernend"
                    WordStatus.UNKNOWN -> "Unbekannt"
                }
                FilterChip(
                    selected = isKnown,
                    onClick = onToggleStatus,
                    label = { Text(statusLabel) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        containerColor = if (word.status == WordStatus.LEARNING) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                        },
                        labelColor = if (word.status == WordStatus.LEARNING) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        }
                    )
                )
            }
        }
    }

    if (showBatchDialog) {
        var draftSelection by remember(wordListIds) { mutableStateOf(wordListIds) }
        AlertDialog(
            onDismissRequest = { showBatchDialog = false },
            title = { Text("Listen für „${word.hanzi}“") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Wird das Wort aus seiner letzten Liste entfernt, fällt es wieder auf „Unbekannt“ zurück.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(4.dp))
                    lists.forEach { list ->
                        val checked = list.id in draftSelection
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    draftSelection = if (isChecked) draftSelection + list.id else draftSelection - list.id
                                }
                            )
                            Text(list.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateWordLists(draftSelection)
                        showBatchDialog = false
                    }
                ) { Text("Speichern") }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDialog = false }) { Text("Abbrechen") }
            }
        )
    }
}
