package com.example.hanzihoeren.logic.analysis

import java.io.File
import java.io.FileInputStream
import kotlin.math.sqrt

/**
 * Experimental audio-energy heuristic for a recorded 16-bit PCM WAV file.
 * Evaluates peak amplitude and RMS energy buckets (0..85) rather than true F0 pitch tracking.
 */
object PitchContourAnalyzer {
    fun analyze(wavFile: File?): Int {
        if (wavFile == null || !wavFile.exists() || wavFile.length() <= 44) return 0
        try {
            FileInputStream(wavFile).use { fis ->
                val skipped = fis.skip(44)
                if (skipped < 44) return 0
                val buffer = ByteArray(1024)
                var read: Int
                var sumSq = 0.0
                var sampleCount = 0
                var maxSample = 0

                while (fis.read(buffer).also { read = it } != -1) {
                    for (i in 0 until read step 2) {
                        if (i + 1 >= read) break
                        val s = ((buffer[i+1].toInt() shl 8) or (buffer[i].toInt() and 0xff)).toShort()
                        sumSq += (s * s).toDouble()
                        sampleCount++
                        if (kotlin.math.abs(s.toInt()) > maxSample) {
                            maxSample = kotlin.math.abs(s.toInt())
                        }
                    }
                }

                if (sampleCount == 0 || maxSample < 150) return 0

                val rms = sqrt(sumSq / sampleCount)
                return when {
                    rms < 200 -> 10
                    rms < 800 -> 55
                    rms < 3000 -> 85
                    else -> 75
                }
            }
        } catch (e: Exception) {
            return 0
        }
    }
}
