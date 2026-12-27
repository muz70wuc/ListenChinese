package com.example.hanzihoeren.logic

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.hanzihoeren.data.*
import com.example.hanzihoeren.logic.audio.TtsManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * Coordinates the `Alle | Bekannt | Listen` vocabulary browser, live search (capped at 150 rows),
 * exact list progress counters ([activeListKnownCount] / [activeListTotalCount]), list CRUD, and
 * word-level TTS playback.
 */
class VocabularyViewModel(
    private val repository: PracticeRepository,
    private val db: AppDatabase,
    private val tts: TtsManager
) : ViewModel() {
    private val wordDao = db.wordDao()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedTab = MutableStateFlow(0) // 0 = Alle, 1 = Bekannt, 2 = Listen
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _selectedListId = MutableStateFlow<Long?>(null)
    val selectedListId: StateFlow<Long?> = _selectedListId.asStateFlow()

    val lists: StateFlow<List<KnownListEntity>> = repository.observeLists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalCount: StateFlow<Int> = wordDao.observeTotalCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val knownCount: StateFlow<Int> = wordDao.observeKnownCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeListTotalCount: StateFlow<Int> = _selectedListId
        .flatMapLatest { id ->
            if (id == null) flowOf(0) else db.knownListDao().observeCountForList(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeListKnownCount: StateFlow<Int> = _selectedListId
        .flatMapLatest { id ->
            if (id == null) flowOf(0) else db.knownListDao().observeKnownCountForList(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val words: StateFlow<List<WordEntity>> = combine(_searchQuery, _selectedTab, _selectedListId) { query, tab, listId ->
        Triple(query, tab, listId)
    }.flatMapLatest { (query, tab, listId) ->
        when {
            tab == 2 && listId != null -> wordDao.observeWordsForListSearch(listId, query)
            tab == 1 -> wordDao.observeKnownSearchWords(query)
            else -> wordDao.observeSearchWords(query)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedTab(tab: Int) {
        _selectedTab.value = tab
    }

    fun setSelectedListId(listId: Long?) {
        _selectedListId.value = listId
    }

    fun createList(name: String) {
        viewModelScope.launch {
            runCatching {
                val listId = repository.createList(name)
                _selectedListId.value = listId
                _selectedTab.value = 2
            }
        }
    }

    fun duplicateList(listId: Long, newName: String) {
        viewModelScope.launch {
            runCatching {
                val newId = repository.duplicateList(listId, newName)
                _selectedListId.value = newId
                _selectedTab.value = 2
            }
        }
    }

    fun copyWordsBetweenLists(fromListId: Long, toListId: Long) {
        viewModelScope.launch {
            repository.copyWordsBetweenLists(fromListId, toListId)
        }
    }

    fun moveWordsBetweenLists(fromListId: Long, toListId: Long) {
        viewModelScope.launch {
            repository.moveWordsBetweenLists(fromListId, toListId)
        }
    }

    fun renameList(listId: Long, name: String) {
        viewModelScope.launch {
            repository.renameList(listId, name)
        }
    }

    fun deleteList(listId: Long) {
        viewModelScope.launch {
            repository.deleteList(listId)
            if (_selectedListId.value == listId) {
                _selectedListId.value = null
            }
        }
    }

    fun getWordListIds(wordId: Long, onResult: (List<Long>) -> Unit) {
        viewModelScope.launch {
            runCatching {
                repository.getListIdsForWord(wordId)
            }.onSuccess { onResult(it) }
        }
    }

    fun toggleWordInList(listId: Long, wordId: Long) {
        viewModelScope.launch {
            repository.toggleWordInList(listId, wordId)
        }
    }

    fun updateWordLists(wordId: Long, selectedListIds: Set<Long>) {
        viewModelScope.launch {
            repository.updateWordLists(wordId, selectedListIds)
        }
    }

    fun setWordStatus(wordId: Long, status: WordStatus) {
        viewModelScope.launch {
            repository.setWordStatus(wordId, status)
        }
    }

    fun speak(text: String) {
        tts.speak(text)
    }

    override fun onCleared() {
        tts.shutdown()
        super.onCleared()
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = context.applicationContext
                val db = AppDatabase.getInstance(app)
                return VocabularyViewModel(PracticeRepository(db), db, TtsManager(app)) as T
            }
        }
    }
}
