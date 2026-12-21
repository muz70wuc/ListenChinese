package com.example.hanzihoeren.logic

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.hanzihoeren.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class TestQuestion(
    val prompt: String,
    val pinyin: String,
    val options: List<String>,
    val correctOptionIndex: Int,
    val wordId: Long
)

class TestPracticeViewModel(
    private val repository: PracticeRepository,
    db: AppDatabase,
    private val tts: TtsManager
) : ViewModel() {
    private val wordDao = db.wordDao()
    private val knownListDao = db.knownListDao()

    private val _selectedListId = MutableStateFlow<Long?>(null)
    val selectedListId: StateFlow<Long?> = _selectedListId.asStateFlow()

    private val _targetQuestionCount = MutableStateFlow(10)
    val targetQuestionCount: StateFlow<Int> = _targetQuestionCount.asStateFlow()

    val lists: StateFlow<List<KnownListEntity>> = repository.observeLists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

    init {
        loadTest()
    }

    fun setSelectedList(listId: Long?) {
        _selectedListId.value = listId
        loadTest()
    }

    fun setQuestionCount(count: Int) {
        _targetQuestionCount.value = count
        loadTest()
    }

    fun loadTest() {
        viewModelScope.launch {
            val listId = _selectedListId.value
            val candidatePool = if (listId == null) {
                wordDao.getRandomKnownWords(100)
            } else {
                knownListDao.getRandomWordsForList(listId, 100)
            }

            if (candidatePool.isEmpty()) {
                _questions.value = emptyList()
                _isCompleted.value = true
                return@launch
            }

            // Weighted selection: prioritize words with higher error rates / weakness
            val sortedPool = candidatePool.sortedByDescending { Ranking.weakness(it) }
            val countToTake = minOf(_targetQuestionCount.value, sortedPool.size)
            val selectedWords = sortedPool.take(countToTake).shuffled()

            val qList = mutableListOf<TestQuestion>()
            for (w in selectedWords) {
                val distractors = wordDao.getRandomDistractors(w.id)
                val options = (distractors.map { it.translation } + w.translation).shuffled()
                val correctIdx = options.indexOf(w.translation)
                qList.add(
                    TestQuestion(
                        prompt = w.hanzi,
                        pinyin = w.pinyin,
                        options = options,
                        correctOptionIndex = correctIdx,
                        wordId = w.id
                    )
                )
            }
            _questions.value = qList
            _currentIndex.value = 0
            _selectedAnswer.value = null
            _correctCount.value = 0
            _isCompleted.value = false
        }
    }

    fun selectAnswer(index: Int) {
        if (_selectedAnswer.value != null) return
        _selectedAnswer.value = index
        val q = _questions.value.getOrNull(_currentIndex.value) ?: return
        if (index == q.correctOptionIndex) {
            _correctCount.value += 1
        }
    }

    fun nextQuestion() {
        val qList = _questions.value
        if (_currentIndex.value + 1 < qList.size) {
            _currentIndex.value += 1
            _selectedAnswer.value = null
        } else {
            _isCompleted.value = true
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
                return TestPracticeViewModel(PracticeRepository(db), db, TtsManager(app)) as T
            }
        }
    }
}
