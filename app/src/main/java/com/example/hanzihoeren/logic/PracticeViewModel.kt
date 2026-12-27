package com.example.hanzihoeren.logic

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.hanzihoeren.data.*
import com.example.hanzihoeren.logic.audio.TtsManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Drives the listening practice screen (`n+0` intensive vs. `n+1` comprehensible input).
 * Fetches the top [TOP_N] ranked candidate sentences from [PracticeRepository], plays audio
 * blindly via [TtsManager], and records per-word comprehension results upon advancing.
 */
class PracticeViewModel(
    private val repository: PracticeRepository,
    private val tts: TtsManager,
    private val random: Random = Random.Default
) : ViewModel() {

    private data class Current(val ranked: RankedSentence, val chips: List<WordChip>)

    private val _state = MutableStateFlow<PracticeUiState>(
        PracticeUiState.Loading(PracticeMode.N_PLUS_0, speechRate = 1.0f)
    )
    val state: StateFlow<PracticeUiState> = _state.asStateFlow()

    val ttsStatus: StateFlow<TtsManager.Status> = tts.status
    val speaking: StateFlow<Boolean> = tts.speaking

    private val _selectedListId = MutableStateFlow<Long?>(null)
    val selectedListId: StateFlow<Long?> = _selectedListId.asStateFlow()

    val lists: StateFlow<List<KnownListEntity>> = repository.observeLists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var mode = PracticeMode.N_PLUS_0
    private var current: Current? = null
    private var lastSentenceId: Long? = null
    private var loadJob: Job? = null
    private var submitting = false

    init {
        loadNext()
    }

    fun setMode(newMode: PracticeMode) {
        if (newMode == mode) return
        mode = newMode
        lastSentenceId = null
        loadNext()
    }

    fun setSelectedList(listId: Long?) {
        if (_selectedListId.value == listId) return
        _selectedListId.value = listId
        lastSentenceId = null
        loadNext()
    }

    fun toggleMode() = setMode(
        if (mode == PracticeMode.N_PLUS_0) PracticeMode.N_PLUS_1 else PracticeMode.N_PLUS_0
    )

    fun replay() {
        current?.let { tts.speak(it.ranked.sentence.hanzi) }
    }

    fun setSpeed(rate: Float) {
        tts.setRate(rate)
        _state.update { s ->
            when (s) {
                is PracticeUiState.Loading -> s.copy(speechRate = rate)
                is PracticeUiState.Empty -> s.copy(speechRate = rate)
                is PracticeUiState.Blind -> s.copy(speechRate = rate)
                is PracticeUiState.Revealed -> s.copy(speechRate = rate)
            }
        }
        replay()
    }

    private fun loadNext() {
        loadJob?.cancel()
        tts.stop()
        val rate = tts.currentRate
        val listId = _selectedListId.value
        loadJob = viewModelScope.launch {
            _state.value = PracticeUiState.Loading(mode, rate)
            val pool = repository.nextSentences(mode, TOP_N, listId)
            if (pool.isEmpty()) {
                current = null
                _state.value = PracticeUiState.Empty(mode, rate)
                return@launch
            }
            val candidates = pool.filter { it.sentence.id != lastSentenceId }.ifEmpty { pool }
            val pick = candidates.random(random)
            val chips = buildChips(pick)
            current = Current(pick, chips)
            _state.value = PracticeUiState.Blind(
                mode = mode,
                speechRate = rate,
                sentenceId = pick.sentence.id,
                charCount = pick.sentence.length,
                wordCount = chips.size
            )
            tts.speak(pick.sentence.hanzi)
        }
    }

    private fun buildChips(r: RankedSentence): List<WordChip> {
        val hanzi = r.sentence.hanzi
        return r.words
            .distinctBy { it.id }
            .sortedBy { w -> hanzi.indexOf(w.hanzi).let { if (it < 0) Int.MAX_VALUE else it } }
            .map { w ->
                WordChip(
                    id = w.id,
                    hanzi = w.hanzi,
                    pinyin = w.pinyin,
                    translation = w.translation,
                    status = w.status,
                    weakness = Ranking.weakness(w),
                    isTarget = r.targetWord?.id == w.id
                )
            }
    }

    fun reveal() {
        val cur = current ?: return
        val s = _state.value as? PracticeUiState.Blind ?: return
        _state.value = PracticeUiState.Revealed(
            mode = s.mode,
            speechRate = s.speechRate,
            sentenceId = cur.ranked.sentence.id,
            hanzi = cur.ranked.sentence.hanzi,
            pinyin = cur.ranked.sentence.pinyin,
            translation = cur.ranked.sentence.translation,
            score = cur.ranked.score,
            chips = cur.chips,
            missedWordIds = emptySet()
        )
    }

    fun toggleMissed(wordId: Long) {
        _state.update { s ->
            if (s !is PracticeUiState.Revealed || s.chips.none { it.id == wordId }) s
            else s.copy(
                missedWordIds = if (wordId in s.missedWordIds) s.missedWordIds - wordId
                else s.missedWordIds + wordId
            )
        }
    }

    fun submitAndNext() {
        val cur = current ?: return
        val revealed = _state.value as? PracticeUiState.Revealed ?: return
        if (submitting) return
        submitting = true
        viewModelScope.launch {
            try {
                val results = cur.chips.associate { it.id to (it.id !in revealed.missedWordIds) }
                repository.recordPractice(cur.ranked.sentence.id, results)
                lastSentenceId = cur.ranked.sentence.id
            } finally {
                submitting = false
            }
            loadNext()
        }
    }

    fun skip() {
        lastSentenceId = current?.ranked?.sentence?.id
        loadNext()
    }

    fun markWordAsLearning(wordId: Long) {
        viewModelScope.launch {
            repository.setWordStatus(wordId, WordStatus.LEARNING)
            current = current?.let { c ->
                c.copy(chips = c.chips.map {
                    if (it.id == wordId) it.copy(status = WordStatus.LEARNING, isTarget = false) else it
                })
            }
            _state.update { s ->
                if (s is PracticeUiState.Revealed) {
                    s.copy(chips = s.chips.map {
                        if (it.id == wordId) it.copy(status = WordStatus.LEARNING, isTarget = false) else it
                    })
                } else s
            }
        }
    }

    override fun onCleared() {
        tts.shutdown()
        super.onCleared()
    }

    companion object {
        private const val TOP_N = 10

        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = context.applicationContext
                val repo = PracticeRepository(AppDatabase.getInstance(app))
                return PracticeViewModel(repo, TtsManager(app)) as T
            }
        }
    }
}
