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
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Bridges Android's callback-based [SpeechRecognizer] (`zh-CN`, offline preferred) to a
 * suspending call on the main dispatcher. Always destroys the recognizer instance on result,
 * error, or start failure.
 */
object SpeechRecognitionEngine {
    suspend fun recognize(context: Context): String? = withContext(Dispatchers.Main) {
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                return@withContext null
            }
            suspendCancellableCoroutine { continuation ->
                val recognizer = try {
                    SpeechRecognizer.createSpeechRecognizer(context)
                } catch (e: Exception) {
                    if (continuation.isActive) continuation.resume(null)
                    return@suspendCancellableCoroutine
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
                    override fun onError(error: Int) {
                        try { recognizer.destroy() } catch (_: Exception) {}
                        if (continuation.isActive) continuation.resume(null)
                    }
                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        try { recognizer.destroy() } catch (_: Exception) {}
                        if (continuation.isActive) {
                            continuation.resume(matches?.firstOrNull())
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                try {
                    recognizer.startListening(intent)
                } catch (e: Exception) {
                    try { recognizer.destroy() } catch (_: Exception) {}
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        } catch (e: Exception) {
            null
        }
    }
}
