package com.example.hanzihoeren.logic

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.hanzihoeren.data.*
import com.example.hanzihoeren.logic.analysis.PitchContourAnalyzer
import com.example.hanzihoeren.logic.analysis.ToneSandhiNormalizer
import com.example.hanzihoeren.logic.audio.AudioRecorderManager
import com.example.hanzihoeren.logic.audio.SpeechRecognitionEngine
import com.example.hanzihoeren.logic.audio.TtsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/** Unified target item for either word pronunciation mode or `n+0` sentence mode. */
data class SpeechPracticeItem(
    val id: Long,
    val text: String,
    val pinyin: String,
    val translation: String,
    val isSentence: Boolean
)

/**
 * Coordinates the experimental pronunciation trainer (WIP) with separate word (max. 8 s) and
 * `n+0` sentence (max. 15 s) modes. Ensures [AudioRecorderManager] releases the microphone before
 * invoking [SpeechRecognitionEngine], manages custom reference WAV files (SHA-256 filenames with
 * TTS fallback), and synchronizes all [MediaPlayer] lifecycles.
 */
class SpeechPracticeViewModel(
    private val repository: PracticeRepository,
    db: AppDatabase,
    private val tts: TtsManager,
    private val context: Context
) : ViewModel() {

    private val pronunciationStatDao = db.pronunciationStatDao()
    private val customReferenceDao = db.customReferenceDao()
    private val referencePlayerLock = Any()
    private var referenceMediaPlayer: MediaPlayer? = null
    private var evalJob: Job? = null

    val recorderManager = AudioRecorderManager(context).apply {
        onAutoStop = {
            _isRecording.value = false
            val item = practiceItems.value.getOrNull(_currentIndex.value)
            if (item != null) {
                evaluate(item.text, item.isSentence)
            }
        }
    }

    val liveLevel: StateFlow<Float> = recorderManager.liveLevel

    private val _selectedListId = MutableStateFlow<Long?>(null)
    val selectedListId: StateFlow<Long?> = _selectedListId.asStateFlow()

    private val _practiceModeWord = MutableStateFlow(true)
    val practiceModeWord: StateFlow<Boolean> = _practiceModeWord.asStateFlow()

    val lists: StateFlow<List<KnownListEntity>> = repository.observeLists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val words: StateFlow<List<WordEntity>> = _selectedListId
        .flatMapLatest { listId ->
            if (listId == null) repository.observeKnownWords()
            else repository.observeWordsForList(listId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pronunciationStats: StateFlow<List<PronunciationStatEntity>> = pronunciationStatDao.observeAllStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Sort only when list/mode/words change (not on every pronunciationStat update)
    // so the currently practiced item never jumps out from under the user's finger.
    @OptIn(ExperimentalCoroutinesApi::class)
    val practiceItems: StateFlow<List<SpeechPracticeItem>> = combine(_selectedListId, _practiceModeWord, words) { listId, isWord, wordList ->
        Triple(listId, isWord, wordList)
    }.flatMapLatest { (listId, isWord, wordList) ->
        flow {
            val statMap = pronunciationStats.value.associateBy { it.targetText }
            val items = if (isWord) {
                wordList.map { w ->
                    SpeechPracticeItem(
                        id = w.id,
                        text = w.hanzi,
                        pinyin = w.pinyin,
                        translation = w.translation,
                        isSentence = false
                    )
                }
            } else {
                repository.nextSentences(PracticeMode.N_PLUS_0, 50, listId).map { s ->
                    SpeechPracticeItem(
                        id = s.sentence.id,
                        text = s.sentence.hanzi,
                        pinyin = s.sentence.pinyin,
                        translation = s.sentence.translation,
                        isSentence = true
                    )
                }
            }
            emit(
                items.sortedWith(
                    compareBy(
                        { statMap[it.text]?.let { stat -> if (stat.attempts == 0) 0 else 1 } ?: 0 },
                        { statMap[it.text]?.avgScore ?: 0 },
                        { statMap[it.text]?.attempts ?: 0 }
                    )
                )
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _lastResult = MutableStateFlow<SpeechResult?>(null)
    val lastResult: StateFlow<SpeechResult?> = _lastResult.asStateFlow()

    private val _hasCustomReference = MutableStateFlow(false)
    val hasCustomReference: StateFlow<Boolean> = _hasCustomReference.asStateFlow()

    data class SpeechResult(
        val recognizedText: String,
        val textScore: Int,
        val pitchScore: Int,
        val finalScore: Int,
        val isSentence: Boolean = false
    )

    init {
        viewModelScope.launch {
            combine(practiceItems, _currentIndex) { items, index ->
                items.getOrNull(index)?.text
            }.distinctUntilChanged().collect { targetText ->
                refreshCustomReferenceState(targetText)
            }
        }
    }

    private suspend fun refreshCustomReferenceState(targetText: String?) {
        if (targetText.isNullOrBlank()) {
            _hasCustomReference.value = false
            return
        }
        val exists = withContext(Dispatchers.IO) {
            val path = customReferenceDao.getReferencePath(targetText)
            path != null && File(path).exists()
        }
        _hasCustomReference.value = exists
    }

    fun setSelectedList(listId: Long?) {
        if (_selectedListId.value == listId) return
        stopAudioAndRecording()
        _selectedListId.value = listId
        _currentIndex.value = 0
        _lastResult.value = null
        _errorMessage.value = null
    }

    fun setPracticeMode(isWord: Boolean) {
        if (_practiceModeWord.value == isWord) return
        stopAudioAndRecording()
        _practiceModeWord.value = isWord
        _currentIndex.value = 0
        _lastResult.value = null
        _errorMessage.value = null
    }

    fun startRecording() {
        evalJob?.cancel()
        evalJob = null
        stopReferencePlayback()
        recorderManager.stopPlayback()
        _errorMessage.value = null
        _lastResult.value = null
        val duration = if (_practiceModeWord.value) MAX_WORD_RECORDING_MS else MAX_SENTENCE_RECORDING_MS
        val err = recorderManager.startRecording(duration)
        if (err != null) {
            _errorMessage.value = err
            _isRecording.value = false
        } else {
            _isRecording.value = true
        }
    }

    fun stopRecording() {
        _isRecording.value = false
        recorderManager.stopRecording()
        if (!recorderManager.hasRecording) {
            _errorMessage.value = "Keine Audio-Daten aufgenommen. Mikrofon prüfen oder lauter sprechen."
        }
    }

    fun playRecording() {
        stopReferencePlayback()
        if (recorderManager.hasRecording) {
            recorderManager.playRecording()
        } else {
            _errorMessage.value = "Keine Aufnahme vorhanden zum Anhören."
        }
    }

    fun evaluate(targetText: String, isSentence: Boolean = !_practiceModeWord.value) {
        evalJob?.cancel()
        _isRecording.value = false
        // Always stop AudioRecord before starting SpeechRecognizer so both never contend for the mic.
        val audioFile = recorderManager.stopRecording()
        if (audioFile == null || !audioFile.exists() || audioFile.length() <= 44) {
            _errorMessage.value = "Bitte zuerst eine Aufnahme starten und aufnehmen!"
            return
        }
        evalJob = viewModelScope.launch(Dispatchers.Default) {
            runCatching {
                val timeoutMs = if (isSentence) {
                    SpeechRecognitionEngine.SENTENCE_TIMEOUT_MS
                } else {
                    SpeechRecognitionEngine.WORD_TIMEOUT_MS
                }
                val recognized = SpeechRecognitionEngine.recognize(context, timeoutMs)
                // Experimental scoring: Levenshtein text similarity (70%) + RMS energy buckets (30%).
                val textScore = if (isSentence) {
                    ToneSandhiNormalizer.calculateSentenceSimilarity(targetText, recognized)
                } else {
                    ToneSandhiNormalizer.calculateSimilarity(targetText, recognized)
                }
                val pitchScore = PitchContourAnalyzer.analyze(audioFile)

                if (textScore == 0 && pitchScore == 0) {
                    withContext(Dispatchers.Main) {
                        _errorMessage.value = "Kein Ton oder keine Sprache erkannt (WAV: ${audioFile.length()} Bytes). Bitte lauter sprechen."
                    }
                    return@runCatching
                }

                val finalScore = ((textScore * 0.7 + pitchScore * 0.3)).toInt().coerceIn(0, 100)

                val res = SpeechResult(
                    recognizedText = recognized ?: "(Keine Offline-Erkennung)",
                    textScore = textScore,
                    pitchScore = pitchScore,
                    finalScore = finalScore,
                    isSentence = isSentence
                )
                _lastResult.value = res

                val existing = pronunciationStatDao.getStat(targetText)
                val attempts = (existing?.attempts ?: 0) + 1
                val totalScoreSum = (existing?.totalScoreSum ?: 0) + finalScore
                pronunciationStatDao.upsertStat(
                    PronunciationStatEntity(
                        targetText = targetText,
                        attempts = attempts,
                        totalScoreSum = totalScoreSum,
                        lastScore = finalScore,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException) throw e
                withContext(Dispatchers.Main) {
                    _errorMessage.value = "Auswertungs-Fehler: ${e.localizedMessage ?: e.toString()}"
                }
            }
        }
    }

    fun playReference(targetText: String) {
        recorderManager.stopPlayback()
        stopReferencePlayback()
        viewModelScope.launch(Dispatchers.IO) {
            val customPath = customReferenceDao.getReferencePath(targetText)
            if (customPath != null && File(customPath).exists()) {
                withContext(Dispatchers.Main) {
                    try {
                        val player = MediaPlayer().apply {
                            setOnCompletionListener { p ->
                                synchronized(referencePlayerLock) {
                                    if (referenceMediaPlayer === p) referenceMediaPlayer = null
                                }
                                try { p.release() } catch (_: Exception) {}
                            }
                            setOnErrorListener { p, _, _ ->
                                synchronized(referencePlayerLock) {
                                    if (referenceMediaPlayer === p) referenceMediaPlayer = null
                                }
                                try { p.release() } catch (_: Exception) {}
                                tts.speak(targetText)
                                true
                            }
                            setDataSource(customPath)
                            prepare()
                            start()
                        }
                        synchronized(referencePlayerLock) {
                            referenceMediaPlayer = player
                        }
                    } catch (_: Exception) {
                        stopReferencePlayback()
                        tts.speak(targetText)
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    _hasCustomReference.value = false
                    tts.speak(targetText)
                }
            }
        }
    }

    fun setCustomReference(targetText: String, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val destFile = File(context.filesDir, "ref_${stableHash(targetText)}.audio")
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Referenzdatei konnte nicht geöffnet werden.")
                inputStream.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
                if (destFile.length() == 0L) {
                    destFile.delete()
                    throw IllegalStateException("Ausgewählte Datei ist leer.")
                }
                customReferenceDao.upsertReference(
                    CustomReferenceEntity(targetText = targetText, audioPath = destFile.absolutePath)
                )
                refreshCustomReferenceState(targetText)
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _errorMessage.value = "Fehler beim Laden der Referenzdatei: ${e.message}"
                }
            }
        }
    }

    fun resetCustomReference(targetText: String) {
        stopReferencePlayback()
        viewModelScope.launch(Dispatchers.IO) {
            val existing = customReferenceDao.getReferencePath(targetText)
            customReferenceDao.deleteReference(targetText)
            if (existing != null) {
                runCatching { File(existing).delete() }
            }
            refreshCustomReferenceState(targetText)
        }
    }

    fun nextItem(size: Int) {
        if (size <= 0) return
        stopAudioAndRecording()
        _currentIndex.value = (_currentIndex.value + 1) % size
        _lastResult.value = null
        _errorMessage.value = null
    }

    fun clearError() {
        _errorMessage.value = null
    }

    private fun stopAudioAndRecording() {
        evalJob?.cancel()
        evalJob = null
        _isRecording.value = false
        recorderManager.stopRecording()
        recorderManager.stopPlayback()
        stopReferencePlayback()
    }

    private fun stopReferencePlayback() {
        val playerToRelease = synchronized(referencePlayerLock) {
            val current = referenceMediaPlayer
            referenceMediaPlayer = null
            current
        }
        try { playerToRelease?.release() } catch (_: Exception) {}
    }

    private fun stableHash(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    override fun onCleared() {
        evalJob?.cancel()
        stopReferencePlayback()
        recorderManager.release()
        tts.shutdown()
        super.onCleared()
    }

    companion object {
        const val MAX_WORD_RECORDING_MS = 8000L
        const val MAX_SENTENCE_RECORDING_MS = 15000L

        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = context.applicationContext
                val db = AppDatabase.getInstance(app)
                val repo = PracticeRepository(db)
                return SpeechPracticeViewModel(repo, db, TtsManager(app), app) as T
            }
        }
    }
}
