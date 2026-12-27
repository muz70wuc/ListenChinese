package com.example.hanzihoeren.logic.analysis

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream

class PitchContourAnalyzerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun writeWav(amplitude: Short, sampleCount: Int = 1600): File {
        val file = tempFolder.newFile("test_${amplitude}_${sampleCount}.wav")
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        FileOutputStream(file).use { out ->
            out.write(header)
            val pcm = ByteArray(sampleCount * 2)
            for (i in 0 until sampleCount) {
                pcm[i * 2] = (amplitude.toInt() and 0xff).toByte()
                pcm[i * 2 + 1] = ((amplitude.toInt() shr 8) and 0xff).toByte()
            }
            out.write(pcm)
        }
        return file
    }

    @Test
    fun analyze_nullOrMissingOrHeaderOnly_returns0() {
        assertEquals(0, PitchContourAnalyzer.analyze(null))
        assertEquals(0, PitchContourAnalyzer.analyze(File(tempFolder.root, "missing.wav")))
        assertEquals(0, PitchContourAnalyzer.analyze(writeWav(amplitude = 0, sampleCount = 0)))
    }

    @Test
    fun analyze_silenceBelowThreshold_returns0() {
        assertEquals(0, PitchContourAnalyzer.analyze(writeWav(amplitude = 100)))
    }

    @Test
    fun analyze_energyBuckets_matchExpectedScores() {
        assertEquals(10, PitchContourAnalyzer.analyze(writeWav(amplitude = 180)))
        assertEquals(55, PitchContourAnalyzer.analyze(writeWav(amplitude = 500)))
        assertEquals(85, PitchContourAnalyzer.analyze(writeWav(amplitude = 1500)))
        assertEquals(75, PitchContourAnalyzer.analyze(writeWav(amplitude = 5000)))
    }
}
