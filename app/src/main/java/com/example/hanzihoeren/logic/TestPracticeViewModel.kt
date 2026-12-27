package com.example.hanzihoeren.logic

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.hanzihoeren.data.*
import com.example.hanzihoeren.logic.audio.TtsManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.random.Random

/** A single multiple-choice question mapping a Hanzi prompt to four unique translations. */
data class TestQuestion(
    val prompt: String,
    val pinyin: String,
    val options: List<String>,
    val correctOptionIndex: Int,
    val wordId: Long
)

object TestSelector {
    /**
     * Selects up to [requestedCount] (clamped to 1..pool.size) words from [pool],
     * prioritizing entries with higher [Ranking.weakness] and shuffling ties and display order.
     */
    fun selectWeighted(
        pool: List<WordEntity>,
        requestedCount: Int,
        random: Random = Random.Default
    ): List<WordEntity> {
        if (pool.isEmpty()) return emptyList()
        val count = requestedCount.coerceIn(1, pool.size)
        return pool
            .shuffled(random)
            .sortedByDescending { Ranking.weakness(it) }
            .take(count)
            .shuffled(random)
    }
}

class TestPracticeViewModel(
    private val repository: PracticeRepository,
    db: AppDatabase,
    private val tts: TtsManager,
    private val random: Random = Random.Default
) : ViewModel() {
    private val wordDao = db.wordDao()
    private val knownListDao = db.knownListDao()

    private val _selectedListId = MutableStateFlow<Long?>(null)
    val selectedListId: StateFlow<Long?> = _selectedListId.asStateFlow()

    private val _targetQuestionCount = MutableStateFlow(10)
    val targetQuestionCount: StateFlow<Int> = _targetQuestionCount.asStateFlow()

    val lists: StateFlow<List<KnownListEntity>> = repository.observeLists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val availableCount: StateFlow<Int> = _selectedListId
        .flatMapLatest { listId ->
            if (listId == null) wordDao.observeKnownCount()
            else knownListDao.observeKnownCountForList(listId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _questions = MutableStateFlow<List<TestQuestion>>(emptyList())
    val questions: StateFlow<List<TestQuestion>> = _questions.asStateFlow()

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _selectedAnswer = MutableStateFlow<Int?>(null)
    val selectedAnswer: StateFlow<Int?> = _selectedAnswer.asStateFlow()

    private val _correctCount = MutableStateFlow(0)
    val correctCount: StateFlow<Int> = _correctCount.asStateFlow()

    private val _isCompleted = MutableStateFlow(false)
    val isCompleted: StateFlow<Boolean> = _isCompleted.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var loadJob: Job? = null

    init {
        loadTest()
        viewModelScope.launch {
            availableCount.collect { count ->
                if (count > 0 && _questions.value.isEmpty() && _errorMessage.value == null) {
                    loadTest()
                } else if (count == 0 && _questions.value.isNotEmpty()) {
                    _questions.value = emptyList()
                    _currentIndex.value = 0
                    _selectedAnswer.value = null
                    _correctCount.value = 0
                    _isCompleted.value = false
                }
            }
        }
    }

    fun setSelectedList(listId: Long?) {
        if (_selectedListId.value == listId) return
        _selectedListId.value = listId
        loadTest()
    }

    fun setQuestionCount(count: Int, reload: Boolean = true) {
        val clamped = count.coerceAtLeast(1)
        _targetQuestionCount.value = clamped
        if (reload) {
            loadTest()
        }
    }

    fun loadTest() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _errorMessage.value = null
            runCatching {
                val listId = _selectedListId.value
                val candidatePool = if (listId == null) {
                    wordDao.getAllKnownWords()
                } else {
                    knownListDao.getKnownWordsForList(listId)
                }

                if (candidatePool.isEmpty()) {
                    _questions.value = emptyList()
                    _currentIndex.value = 0
                    _selectedAnswer.value = null
                    _correctCount.value = 0
                    _isCompleted.value = false
                    return@runCatching
                }

                val selectedWords = TestSelector.selectWeighted(
                    pool = candidatePool,
                    requestedCount = _targetQuestionCount.value,
                    random = random
                )

                val qList = selectedWords.map { w ->
                    val rawDistractors = wordDao.getRandomDistractors(w.id)
                    val uniqueDistractors = rawDistractors
                        .map { it.translation }
                        .filter { it != w.translation }
                        .distinct()
                        .toMutableList()
                    if (uniqueDistractors.size < 3) {
                        val fallbackPool = candidatePool
                            .asSequence()
                            .filter { it.id != w.id && it.translation != w.translation }
                            .map { it.translation }
                            .distinct()
                            .filter { it !in uniqueDistractors }
                            .toList()
                            .shuffled(random)
                        for (candidate in fallbackPool) {
                            if (uniqueDistractors.size >= 3) break
                            uniqueDistractors.add(candidate)
                        }
                    }
                    val options = (uniqueDistractors.take(3) + w.translation).shuffled(random)
                    TestQuestion(
                        prompt = w.hanzi,
                        pinyin = w.pinyin,
                        options = options,
                        correctOptionIndex = options.indexOf(w.translation),
                        wordId = w.id
                    )
                }
                _questions.value = qList
                _currentIndex.value = 0
                _selectedAnswer.value = null
                _correctCount.value = 0
                _isCompleted.value = false
            }.onFailure { e ->
                _errorMessage.value = "Test konnte nicht geladen werden: ${e.localizedMessage ?: "Unbekannter Fehler"}"
                _questions.value = emptyList()
                _currentIndex.value = 0
                _selectedAnswer.value = null
                _correctCount.value = 0
                _isCompleted.value = false
            }
        }
    }

    fun selectAnswer(index: Int) {
        if (_selectedAnswer.value != null) return
        val q = _questions.value.getOrNull(_currentIndex.value) ?: return
        if (index !in q.options.indices) return
        _selectedAnswer.value = index
        if (index == q.correctOptionIndex) {
            _correctCount.value += 1
        }
    }

    fun nextQuestion() {
        val qList = _questions.value
        if (qList.isEmpty()) return
        if (_currentIndex.value + 1 < qList.size) {
            _currentIndex.value += 1
            _selectedAnswer.value = null
        } else {
            _isCompleted.value = true
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun speak(text: String) {
        tts.speak(text)
    }

    override fun onCleared() {
        loadJob?.cancel()
        tts.shutdown()
        super.onCleared()
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = context.applicationContext
                val db = AppDatabase.getInstance(app)
                return TestPracticeViewModel(PracticeRepository(db), db, TtsManager(app)) as T
            }
        }
    }
}
