package com.example.hanzihoeren.logic.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

/**
 * Bridges Android's callback-based [SpeechRecognizer] (`zh-CN`, offline preferred) to a
 * suspending call on the main dispatcher with cancellation and timeout guards.
 *
 * Note: Android's standard [SpeechRecognizer] listens live from the microphone rather than
 * analyzing an already-recorded WAV file; callers must stop [AudioRecorderManager] first.
 */
object SpeechRecognitionEngine {
    const val WORD_TIMEOUT_MS = 8_000L
    const val SENTENCE_TIMEOUT_MS = 12_000L

    suspend fun recognize(
        context: Context,
        timeoutMs: Long = WORD_TIMEOUT_MS
    ): String? = withTimeoutOrNull(timeoutMs.milliseconds) {
        withContext(Dispatchers.Main) {
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                    return@withContext null
                }
                suspendCancellableCoroutine { continuation ->
                    val finished = AtomicBoolean(false)
                    val recognizer = try {
                        SpeechRecognizer.createSpeechRecognizer(context)
                    } catch (_: Exception) {
                        if (finished.compareAndSet(false, true) && continuation.isActive) {
                            continuation.resume(null)
                        }
                        return@suspendCancellableCoroutine
                    }

                    fun finish(result: String?, cancelFirst: Boolean = false) {
                        if (!finished.compareAndSet(false, true)) return
                        if (cancelFirst) {
                            try { recognizer.cancel() } catch (_: Exception) {}
                        }
                        try { recognizer.destroy() } catch (_: Exception) {}
                        if (continuation.isActive) continuation.resume(result)
                    }

                    continuation.invokeOnCancellation {
                        finish(null, cancelFirst = true)
                    }

                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.SIMPLIFIED_CHINESE.toString())
                        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    }

                    recognizer.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {}
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {}
                        override fun onError(error: Int) = finish(null)
                        override fun onResults(results: Bundle?) {
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            finish(matches?.firstOrNull())
                        }
                        override fun onPartialResults(partialResults: Bundle?) {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })

                    try {
                        recognizer.startListening(intent)
                    } catch (_: Exception) {
                        finish(null)
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
