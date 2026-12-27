package com.example.hanzihoeren.logic

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.hanzihoeren.data.*
import com.example.hanzihoeren.logic.analysis.CharacterEvaluator
import com.example.hanzihoeren.logic.analysis.Stroke
import com.example.hanzihoeren.logic.audio.TtsManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** UI projection pairing a single unique Hanzi character with its source word metadata and stats. */
data class CharacterPracticeItem(
    val character: String,
    val pinyin: String,
    val translation: String,
    val stat: CharacterStatEntity?
)

/**
 * Manages Tianzige character-writing practice over known words or a selected list.
 * Keeps character ordering stable during a session so updating [characterStats] does not
 * jump the active index.
 */
class CharacterPracticeViewModel(
    repository: PracticeRepository,
    db: AppDatabase,
    private val tts: TtsManager
) : ViewModel() {
    private val wordDao = db.wordDao()
    private val characterStatDao = db.characterStatDao()

    private val _selectedListId = MutableStateFlow<Long?>(null)
    val selectedListId: StateFlow<Long?> = _selectedListId.asStateFlow()

    private val _showGuideTemplate = MutableStateFlow(true)
    val showGuideTemplate: StateFlow<Boolean> = _showGuideTemplate.asStateFlow()

    val lists: StateFlow<List<KnownListEntity>> = repository.observeLists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val words: StateFlow<List<WordEntity>> = _selectedListId
        .flatMapLatest { listId ->
            if (listId == null) repository.observeKnownWords()
            else repository.observeWordsForList(listId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val characterStats: StateFlow<List<CharacterStatEntity>> = characterStatDao.observeAllStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val orderedCharacters: StateFlow<List<CharacterPracticeItem>> = words
        .map { wordList ->
            val statMap = characterStats.value.associateBy { it.character }
            val chars = mutableSetOf<String>()
            val itemList = mutableListOf<CharacterPracticeItem>()

            for (w in wordList) {
                for (ch in w.hanzi.toCharArray()) {
                    if (ch.toString() in "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ,.?!;:'\"()[]{}<>/\\|-_+=*&^%$#@!~`~¡¢£¤¥¦§¨©ª«¬®¯°±²³´µ¶·¸¹º»¼½¾¿×÷\n\r\t ") continue
                    if (chars.add(ch.toString())) {
                        itemList.add(
                            CharacterPracticeItem(
                                character = ch.toString(),
                                pinyin = w.pinyin,
                                translation = w.translation,
                                stat = statMap[ch.toString()]
                            )
                        )
                    }
                }
            }
            itemList.sortedWith(
                compareBy(
                    { it.stat?.let { st -> if (st.attempts == 0) 0 else 1 } ?: 0 },
                    { it.stat?.avgScore ?: 0 },
                    { it.stat?.attempts ?: 0 }
                )
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Update live stats without re-sorting mid-practice so the current character doesn't jump.
    val practiceItems: StateFlow<List<CharacterPracticeItem>> = combine(orderedCharacters, characterStats) { items, statsList ->
        val statMap = statsList.associateBy { it.character }
        items.map { item -> item.copy(stat = statMap[item.character]) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _lastScore = MutableStateFlow<Int?>(null)
    val lastScore: StateFlow<Int?> = _lastScore.asStateFlow()

    fun toggleGuideTemplate() {
        _showGuideTemplate.value = !_showGuideTemplate.value
    }

    fun setSelectedList(listId: Long?) {
        _selectedListId.value = listId
        _currentIndex.value = 0
        _lastScore.value = null
    }

    fun submitDrawing(strokes: List<Stroke>, targetChar: String) {
        val score = CharacterEvaluator.evaluate(strokes, targetChar)
        _lastScore.value = score
        viewModelScope.launch {
            val existing = characterStatDao.getStat(targetChar)
            val attempts = (existing?.attempts ?: 0) + 1
            val totalScoreSum = (existing?.totalScoreSum ?: 0) + score
            characterStatDao.upsertStat(
                CharacterStatEntity(
                    character = targetChar,
                    attempts = attempts,
                    totalScoreSum = totalScoreSum,
                    lastScore = score,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun nextItem(size: Int) {
        if (size <= 0) return
        _currentIndex.value = (_currentIndex.value + 1) % size
        _lastScore.value = null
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
                return CharacterPracticeViewModel(PracticeRepository(db), db, TtsManager(app)) as T
            }
        }
    }
}
