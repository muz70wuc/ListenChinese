package com.example.hanzihoeren.logic.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Wraps Android [TextToSpeech] for Simplified Chinese (`zh-CN`) playback.
 * Buffers at most one pending utterance while the engine is still initializing so early
 * auto-play calls from ViewModels are not dropped.
 */
class TtsManager(context: Context) {

    sealed interface Status {
        data object Initializing : Status
        data object Ready : Status
        data class Unavailable(val reason: String) : Status
    }

    private val _status = MutableStateFlow<Status>(Status.Initializing)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _speechRate = MutableStateFlow(1.0f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    val currentRate: Float get() = _speechRate.value

    private var tts: TextToSpeech? = null
    private var pending: Pair<String, Float>? = null
    private var released = false
    private var utteranceCounter = 0L

    init {
        tts = TextToSpeech(context.applicationContext) { code -> onInit(code) }
    }

    private fun onInit(code: Int) {
        val engine = tts
        if (released || engine == null) return
        if (code != TextToSpeech.SUCCESS) {
            _status.value = Status.Unavailable("TextToSpeech konnte nicht initialisiert werden.")
            return
        }
        val result = engine.setLanguage(Locale.SIMPLIFIED_CHINESE)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            _status.value = Status.Unavailable(
                "Chinesische Sprachdaten fehlen. Bitte in den Android-Einstellungen " +
                    "(Text-zu-Sprache) eine zh-CN-Stimme installieren."
            )
            return
        }
        engine.setPitch(1.0f)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { _speaking.value = true }
            override fun onDone(utteranceId: String?) { _speaking.value = false }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { _speaking.value = false }
            override fun onError(utteranceId: String?, errorCode: Int) { _speaking.value = false }
            override fun onStop(utteranceId: String?, interrupted: Boolean) { _speaking.value = false }
        })
        _status.value = Status.Ready
        pending?.let { (text, rate) -> pending = null; play(text, rate) }
    }

    fun speak(text: String, rate: Float = currentRate) {
        if (released || text.isBlank()) return
        when (_status.value) {
            Status.Ready -> play(text, rate)
            Status.Initializing -> pending = text to rate
            is Status.Unavailable -> Unit
        }
    }

    private fun play(text: String, rate: Float) {
        val engine = tts ?: return
        engine.setSpeechRate(rate)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "utt-${utteranceCounter++}")
    }

    fun setRate(rate: Float) {
        _speechRate.value = rate
    }

    fun stop() {
        pending = null
        tts?.stop()
        _speaking.value = false
    }

    fun shutdown() {
        if (released) return
        released = true
        pending = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        _speaking.value = false
    }

    companion object {
        const val RATE_NORMAL = 1.0f
        const val RATE_SLOW = 0.75f
        const val RATE_VERY_SLOW = 0.5f
    }
}
