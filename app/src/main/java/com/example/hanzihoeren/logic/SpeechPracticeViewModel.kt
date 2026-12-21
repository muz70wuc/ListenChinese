package com.example.hanzihoeren.logic

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.hanzihoeren.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class SpeechPracticeItem(
    val id: Long,
    val text: String,
    val pinyin: String,
    val translation: String,
    val isSentence: Boolean
)

class SpeechPracticeViewModel(
    private val repository: PracticeRepository,
    db: AppDatabase,
    private val tts: TtsManager,
    private val context: Context
) : ViewModel() {

    private val pronunciationStatDao = db.pronunciationStatDao()
    private val customReferenceDao = db.customReferenceDao()
    val recorderManager = AudioRecorderManager(context).apply {
        onAutoStop = {
            val item = practiceItems.value.getOrNull(_currentIndex.value)
            if (item != null) {
                evaluate(item.text)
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

    @OptIn(ExperimentalCoroutinesApi::class)
    val practiceItems: StateFlow<List<SpeechPracticeItem>> = combine(_selectedListId, _practiceModeWord, words, pronunciationStats) { listId, isWord, wordList, statsList ->
        val statMap = statsList.associateBy { it.targetText }
        val items = mutableListOf<SpeechPracticeItem>()

        if (isWord) {
            for (w in wordList) {
                items.add(
                    SpeechPracticeItem(
                        id = w.id,
                        text = w.hanzi,
                        pinyin = w.pinyin,
                        translation = w.translation,
                        isSentence = false
                    )
                )
            }
        } else {
            val sentencePool = repository.nextSentences(PracticeMode.N_PLUS_0, 50, listId)
            for (s in sentencePool) {
                items.add(
                    SpeechPracticeItem(
                        id = s.sentence.id,
                        text = s.sentence.hanzi,
                        pinyin = s.sentence.pinyin,
                        translation = s.sentence.translation,
                        isSentence = true
                    )
                )
            }
        }
        items.sortedWith(compareBy(
            { statMap[it.text]?.let { stat -> if (stat.attempts == 0) 0 else 1 } ?: 0 },
            { statMap[it.text]?.avgScore ?: 0 },
            { statMap[it.text]?.attempts ?: 0 }
        ))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _lastResult = MutableStateFlow<SpeechResult?>(null)
    val lastResult: StateFlow<SpeechResult?> = _lastResult.asStateFlow()

    data class SpeechResult(
        val recognizedText: String,
        val textScore: Int,
        val pitchScore: Int,
        val finalScore: Int
    )

    fun setSelectedList(listId: Long?) {
        _selectedListId.value = listId
        _currentIndex.value = 0
        _lastResult.value = null
        _errorMessage.value = null
    }

    fun setPracticeMode(isWord: Boolean) {
        _practiceModeWord.value = isWord
        _currentIndex.value = 0
        _lastResult.value = null
        _errorMessage.value = null
    }

    fun startRecording() {
        _errorMessage.value = null
        _lastResult.value = null
        val duration = if (_practiceModeWord.value) 8000L else 15000L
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
        if (recorderManager.hasRecording) {
            recorderManager.playRecording()
        } else {
            _errorMessage.value = "Keine Aufnahme vorhanden zum Anhören."
        }
    }

    fun evaluate(targetText: String) {
        if (!recorderManager.hasRecording) {
            _errorMessage.value = "Bitte zuerst eine Aufnahme starten und aufnehmen!"
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            runCatching {
                val recognized = SpeechRecognitionEngine.recognize(context)
                val audioFile = recorderManager.stopRecording()

                val isWordMode = _practiceModeWord.value
                val textScore = if (isWordMode) {
                    ToneSandhiNormalizer.calculateSimilarity(targetText, recognized)
                } else {
                    ToneSandhiNormalizer.calculateSentenceSimilarity(targetText, recognized)
                }
                val pitchScore = PitchContourAnalyzer.analyze(audioFile)

                if (audioFile == null || !audioFile.exists() || audioFile.length() <= 44 || (textScore == 0 && pitchScore == 0)) {
                    withContext(Dispatchers.Main) {
                        _errorMessage.value = "Kein Ton oder keine Sprache erkannt (WAV: ${audioFile?.length() ?: 0} Bytes). Bitte lauter sprechen."
                    }
                    return@runCatching
                }

                val finalScore = ((textScore * 0.7 + pitchScore * 0.3)).toInt().coerceIn(0, 100)

                val res = SpeechResult(recognized ?: "(Keine Offline-Erkennung)", textScore, pitchScore, finalScore)
                _lastResult.value = res

                val existing = pronunciationStatDao.getStat(targetText)
                val attempts = (existing?.attempts ?: 0) + 1
                val prevSum = existing?.totalScoreSum ?: 0
                val totalScoreSum = prevSum + finalScore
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
                withContext(Dispatchers.Main) {
                    _errorMessage.value = "Auswertungs-Fehler: ${e.localizedMessage ?: e.toString()}"
                }
            }
        }
    }

    fun playReference(targetText: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val customPath = customReferenceDao.getReferencePath(targetText)
            if (customPath != null && File(customPath).exists()) {
                withContext(Dispatchers.Main) {
                    try {
                        android.media.MediaPlayer().apply {
                            setDataSource(customPath)
                            prepare()
                            start()
                        }
                    } catch (e: Exception) {
                        tts.speak(targetText)
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    tts.speak(targetText)
                }
            }
        }
    }

    fun setCustomReference(targetText: String, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val destFile = File(context.filesDir, "ref_${targetText.hashCode()}.wav")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
                customReferenceDao.upsertReference(
                    CustomReferenceEntity(targetText = targetText, audioPath = destFile.absolutePath)
                )
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _errorMessage.value = "Fehler beim Laden der Referenzdatei: ${e.message}"
                }
            }
        }
    }

    fun resetCustomReference(targetText: String) {
        viewModelScope.launch(Dispatchers.IO) {
            customReferenceDao.deleteReference(targetText)
        }
    }

    fun nextItem(size: Int) {
        if (size <= 0) return
        _currentIndex.value = (_currentIndex.value + 1) % size
        _lastResult.value = null
        _errorMessage.value = null
    }

    fun clearError() {
        _errorMessage.value = null
    }

    override fun onCleared() {
        recorderManager.release()
        tts.shutdown()
        super.onCleared()
    }

    companion object {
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
