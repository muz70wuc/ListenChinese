package com.example.hanzihoeren.logic.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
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

/**
 * Records 16 kHz mono 16-bit PCM audio with simple RMS voice activity detection (VAD),
 * writes a RIFF/WAV file into the app cache, and manages playback of the latest recording.
 * All [AudioRecord] transitions are serialized via [recorderLock] so auto-stop and manual
 * stop cannot leak or double-release the microphone handle.
 */
class AudioRecorderManager(private val context: Context) {
    private val recorderLock = Any()
    private val playbackLock = Any()

    @Volatile
    private var recorder: AudioRecord? = null

    @Volatile
    private var recordingThread: Thread? = null

    @Volatile
    private var isRecording = false

    private val outputFile: File = File(context.cacheDir, "speech_recording.pcm")
    private val wavFile: File = File(context.cacheDir, "speech_recording.wav")
    private var mediaPlayer: MediaPlayer? = null

    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private val bufferSize = maxOf(
        AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat).let { if (it > 0) it else 0 },
        3584
    )

    private val _liveLevel = MutableStateFlow(0f)
    val liveLevel: StateFlow<Float> = _liveLevel.asStateFlow()

    val hasRecording: Boolean get() = wavFile.exists() && wavFile.length() > 44

    @Volatile
    var onAutoStop: (() -> Unit)? = null

    fun startRecording(maxDurationMs: Long = 8000L): String? {
        synchronized(recorderLock) {
            if (isRecording) return null
            var localRecorder: AudioRecord? = null
            try {
                outputFile.delete()
                wavFile.delete()
                localRecorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    channelConfig,
                    audioFormat,
                    bufferSize
                )
                if (localRecorder.state != AudioRecord.STATE_INITIALIZED) {
                    localRecorder.release()
                    return "Mikrofon konnte nicht initialisiert werden (AudioRecord state uninitialized)."
                }

                recorder = localRecorder
                isRecording = true
                localRecorder.startRecording()

                recordingThread = Thread({
                    writeAudioDataWithVAD(localRecorder, maxDurationMs)
                }, "AudioRecorderThread").apply { start() }
                return null
            } catch (e: SecurityException) {
                isRecording = false
                try { localRecorder?.release() } catch (_: Exception) {}
                recorder = null
                _liveLevel.value = 0f
                return "Mikrofon-Berechtigung verweigert: ${e.message}"
            } catch (e: Exception) {
                isRecording = false
                try { localRecorder?.release() } catch (_: Exception) {}
                recorder = null
                _liveLevel.value = 0f
                return "Fehler beim Starten der Aufnahme: ${e.message}"
            }
        }
    }

    private fun writeAudioDataWithVAD(localRecorder: AudioRecord, maxDurationMs: Long) {
        val data = ByteArray(bufferSize)
        val startTime = System.currentTimeMillis()
        var speechDetected = false
        var silenceFrames = 0
        val silenceThreshold = 300.0
        val requiredSilenceFrames = 25
        var autoStopped = false

        try {
            FileOutputStream(outputFile).use { fos ->
                while (isRecording) {
                    val read = try {
                        localRecorder.read(data, 0, data.size)
                    } catch (_: Exception) {
                        break
                    }
                    if (read > 0) {
                        fos.write(data, 0, read)

                        var sum = 0.0
                        val shorts = read / 2
                        for (i in 0 until read step 2) {
                            if (i + 1 >= read) break
                            val s = ((data[i + 1].toInt() shl 8) or (data[i].toInt() and 0xff)).toShort()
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
                                autoStopped = true
                            }
                        }

                        if (System.currentTimeMillis() - startTime > maxDurationMs) {
                            isRecording = false
                            autoStopped = true
                        }
                    } else if (read < 0) {
                        break
                    }
                }
            }
            if (outputFile.exists() && outputFile.length() > 0) {
                rawPcmToWavFixed(outputFile, wavFile, sampleRate)
            }
        } catch (e: IOException) {
            e.printStackTrace()
        } finally {
            // Always release AudioRecord on auto-stop or read error so the mic is never leaked.
            synchronized(recorderLock) {
                if (recorder === localRecorder) {
                    isRecording = false
                    try { localRecorder.stop() } catch (_: Exception) {}
                    try { localRecorder.release() } catch (_: Exception) {}
                    recorder = null
                    recordingThread = null
                }
            }
            _liveLevel.value = 0f
        }

        if (autoStopped && speechDetected && wavFile.exists() && wavFile.length() > 44) {
            onAutoStop?.invoke()
        }
    }

    fun stopRecording(): File? {
        val threadToJoin: Thread?
        synchronized(recorderLock) {
            isRecording = false
            val currentRecorder = recorder
            recorder = null
            threadToJoin = recordingThread
            recordingThread = null
            if (currentRecorder != null) {
                try { currentRecorder.stop() } catch (_: Exception) {}
                try { currentRecorder.release() } catch (_: Exception) {}
            }
        }
        if (threadToJoin != null && threadToJoin !== Thread.currentThread()) {
            try { threadToJoin.join(500) } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        _liveLevel.value = 0f
        return if (hasRecording) wavFile else null
    }

    fun playRecording() {
        if (!hasRecording) return
        try {
            stopPlayback()
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setOnCompletionListener { p ->
                    synchronized(playbackLock) {
                        if (mediaPlayer === p) mediaPlayer = null
                    }
                    try { p.release() } catch (_: Exception) {}
                }
                setOnErrorListener { p, _, _ ->
                    synchronized(playbackLock) {
                        if (mediaPlayer === p) mediaPlayer = null
                    }
                    try { p.release() } catch (_: Exception) {}
                    true
                }
                setDataSource(wavFile.absolutePath)
                prepare()
                start()
            }
            synchronized(playbackLock) {
                mediaPlayer = player
            }
        } catch (e: Exception) {
            stopPlayback()
            e.printStackTrace()
        }
    }

    fun stopPlayback() {
        val playerToRelease = synchronized(playbackLock) {
            val current = mediaPlayer
            mediaPlayer = null
            current
        }
        try { playerToRelease?.release() } catch (_: Exception) {}
    }

    fun release() {
        onAutoStop = null
        stopRecording()
        stopPlayback()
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
