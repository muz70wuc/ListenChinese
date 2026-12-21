package com.example.hanzihoeren.logic

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.sqrt

class AudioRecorderManager(private val context: Context) {
    private var recorder: AudioRecord? = null
    private var recordingThread: Thread? = null
    private var isRecording = false
    private val outputFile: File = File(context.cacheDir, "speech_recording.pcm")
    private val wavFile: File = File(context.cacheDir, "speech_recording.wav")
    private var mediaPlayer: MediaPlayer? = null

    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private val bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)

    private val _liveLevel = MutableStateFlow(0f)
    val liveLevel: StateFlow<Float> = _liveLevel.asStateFlow()

    val hasRecording: Boolean get() = wavFile.exists() && wavFile.length() > 44

    var onAutoStop: (() -> Unit)? = null

    fun startRecording(maxDurationMs: Long = 8000L): String? {
        if (isRecording) return null
        try {
            outputFile.delete()
            wavFile.delete()
            recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                maxOf(bufferSize, 3584)
            )
            if (recorder?.state != AudioRecord.STATE_INITIALIZED) {
                return "Mikrofon konnte nicht initialisiert werden (AudioRecord state uninitialized)."
            }

            isRecording = true
            recorder?.startRecording()

            recordingThread = Thread {
                writeAudioDataWithVAD(maxDurationMs)
            }.apply { start() }
            return null
        } catch (e: SecurityException) {
            isRecording = false
            return "Mikrofon-Berechtigung verweigert: ${e.message}"
        } catch (e: Exception) {
            isRecording = false
            return "Fehler beim Starten der Aufnahme: ${e.message}"
        }
    }

    private fun writeAudioDataWithVAD(maxDurationMs: Long) {
        val data = ByteArray(bufferSize)
        val startTime = System.currentTimeMillis()
        var speechDetected = false
        var silenceFrames = 0
        val silenceThreshold = 300.0
        val requiredSilenceFrames = 25

        try {
            FileOutputStream(outputFile).use { fos ->
                while (isRecording) {
                    val read = recorder?.read(data, 0, data.size) ?: 0
                    if (read > 0) {
                        fos.write(data, 0, read)

                        var sum = 0.0
                        val shorts = read / 2
                        for (i in 0 until read step 2) {
                            if (i + 1 >= read) break
                            val s = ((data[i+1].toInt() shl 8) or (data[i].toInt() and 0xff)).toShort()
                            sum += (s * s).toDouble()
                        }
                        val rms = if (shorts > 0) sqrt(sum / shorts) else 0.0
                        _liveLevel.value = (rms / 3000.0).toFloat().coerceIn(0f, 1f)

                        if (rms > silenceThreshold) {
                            speechDetected = true
                            silenceFrames = 0
                        } else if (speechDetected) {
                            silenceFrames++
                            if (silenceFrames >= requiredSilenceFrames) {
                                isRecording = false
                            }
                        }

                        if (System.currentTimeMillis() - startTime > maxDurationMs) {
                            isRecording = false
                        }
                    }
                }
            }
            rawPcmToWavFixed(outputFile, wavFile, sampleRate)
            if (speechDetected && wavFile.length() > 44) {
                onAutoStop?.invoke()
            }
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    fun stopRecording(): File? {
        if (!isRecording) return if (hasRecording) wavFile else null
        isRecording = false
        try {
            recorder?.stop()
            recorder?.release()
            recorder = null
            recordingThread?.join(500)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        _liveLevel.value = 0f
        return if (hasRecording) wavFile else null
    }

    fun playRecording() {
        if (!hasRecording) return
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(wavFile.absolutePath)
                prepare()
                start()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun release() {
        stopRecording()
        mediaPlayer?.release()
        mediaPlayer = null
    }

    private fun rawPcmToWavFixed(pcmFile: File, wavFile: File, sampleRate: Int) {
        val channels = 1
        val byteRate = sampleRate * channels * 2
        val dataLen = pcmFile.length()
        val totalLen = dataLen + 36

        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalLen and 0xff).toByte()
        header[5] = ((totalLen shr 8) and 0xff).toByte()
        header[6] = ((totalLen shr 16) and 0xff).toByte()
        header[7] = ((totalLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0
        header[20] = 1; header[21] = 0
        header[22] = channels.toByte(); header[23] = 0
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = (channels * 2).toByte(); header[33] = 0
        header[34] = 16; header[35] = 0
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (dataLen and 0xff).toByte()
        header[41] = ((dataLen shr 8) and 0xff).toByte()
        header[42] = ((dataLen shr 16) and 0xff).toByte()
        header[43] = ((dataLen shr 24) and 0xff).toByte()

        FileOutputStream(wavFile).use { out ->
            out.write(header)
            FileInputStream(pcmFile).use { input ->
                val buf = ByteArray(1024)
                var read: Int
                while (input.read(buf).also { read = it } != -1) {
                    out.write(buf, 0, read)
                }
            }
        }
    }
}
