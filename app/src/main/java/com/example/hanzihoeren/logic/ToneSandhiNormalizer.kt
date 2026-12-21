package com.example.hanzihoeren.logic

object ToneSandhiNormalizer {
    fun calculateSimilarity(target: String, recognized: String?): Int {
        if (recognized.isNullOrBlank()) return 0
        if (target == recognized) return 100
        val cleanTarget = target.replace(Regex("[\\p{P}\\p{S}]"), "")
        val cleanRec = recognized.replace(Regex("[\\p{P}\\p{S}]"), "")
        if (cleanTarget.isEmpty() || cleanRec.isEmpty()) return 0

        var matches = 0
        val minLen = minOf(cleanTarget.length, cleanRec.length)
        for (i in 0 until minLen) {
            if (cleanTarget[i] == cleanRec[i]) matches++
        }
        val score = (matches.toDouble() / cleanTarget.length.toDouble() * 100).toInt().coerceIn(10, 100)
        return if (cleanRec.isEmpty()) 0 else score
    }

    fun calculateSentenceSimilarity(targetSentence: String, recognizedSentence: String?): Int {
        if (recognizedSentence.isNullOrBlank()) return 0
        val cleanTarget = targetSentence.replace(Regex("[\\p{P}\\p{S}]"), "")
        val cleanRec = recognizedSentence.replace(Regex("[\\p{P}\\p{S}]"), "")
        if (cleanTarget.isEmpty() || cleanRec.isEmpty()) return 0

        var matches = 0
        val minLen = minOf(cleanTarget.length, cleanRec.length)
        for (i in 0 until minLen) {
            if (cleanTarget[i] == cleanRec[i]) matches++
        }
        return (matches.toDouble() / cleanTarget.length.toDouble() * 100).toInt().coerceIn(0, 100)
    }
}
