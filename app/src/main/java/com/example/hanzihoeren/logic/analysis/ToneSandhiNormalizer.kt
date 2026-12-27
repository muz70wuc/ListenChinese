package com.example.hanzihoeren.logic.analysis

/**
 * Text similarity scorer comparing recognized Chinese text against a target word or sentence.
 * Strips punctuation, symbols, and whitespace before computing normalized Levenshtein similarity.
 */
object ToneSandhiNormalizer {
    private val NON_CONTENT_REGEX = Regex("[\\p{P}\\p{S}\\s]+")

    private fun normalize(input: String): String =
        input.replace(NON_CONTENT_REGEX, "")

    /**
     * Normalized Levenshtein similarity (0..100) between cleaned target and recognized word.
     * Note: pure character similarity without Pinyin/tone-sandhi transcription.
     */
    fun calculateSimilarity(target: String, recognized: String?): Int {
        if (recognized.isNullOrBlank()) return 0
        val cleanTarget = normalize(target)
        val cleanRec = normalize(recognized)
        if (cleanTarget.isEmpty() || cleanRec.isEmpty()) return 0
        if (cleanTarget == cleanRec) return 100

        val distance = levenshteinDistance(cleanTarget, cleanRec)
        val maxLen = maxOf(cleanTarget.length, cleanRec.length)
        return ((1.0 - distance.toDouble() / maxLen.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    }

    /**
     * Normalized Levenshtein similarity (0..100) between cleaned target and recognized sentence.
     * Resilient to single inserted/missing characters compared to positional index matching.
     */
    fun calculateSentenceSimilarity(targetSentence: String, recognizedSentence: String?): Int {
        if (recognizedSentence.isNullOrBlank()) return 0
        val cleanTarget = normalize(targetSentence)
        val cleanRec = normalize(recognizedSentence)
        if (cleanTarget.isEmpty() || cleanRec.isEmpty()) return 0
        if (cleanTarget == cleanRec) return 100

        val distance = levenshteinDistance(cleanTarget, cleanRec)
        val maxLen = maxOf(cleanTarget.length, cleanRec.length)
        return ((1.0 - distance.toDouble() / maxLen.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    }

    internal fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
