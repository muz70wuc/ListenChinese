package com.example.hanzihoeren.logic.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToneSandhiNormalizerTest {

    @Test
    fun wordSimilarity_exactMatch_returns100() {
        assertEquals(100, ToneSandhiNormalizer.calculateSimilarity("你好", "你好"))
    }

    @Test
    fun wordSimilarity_ignoresPunctuationAndWhitespace() {
        assertEquals(100, ToneSandhiNormalizer.calculateSimilarity("你好！", " 你 好 "))
    }

    @Test
    fun wordSimilarity_nullOrBlank_returns0() {
        assertEquals(0, ToneSandhiNormalizer.calculateSimilarity("你好", null))
        assertEquals(0, ToneSandhiNormalizer.calculateSimilarity("你好", "   "))
        assertEquals(0, ToneSandhiNormalizer.calculateSimilarity("你好", "？！"))
    }

    @Test
    fun wordSimilarity_completelyDifferent_returns0Not10() {
        // Regression test: previously coerced 0 matches to 10.
        assertEquals(0, ToneSandhiNormalizer.calculateSimilarity("你好", "再见"))
    }

    @Test
    fun wordSimilarity_partialMatch_scoresProportionally() {
        assertEquals(50, ToneSandhiNormalizer.calculateSimilarity("你好", "你啊"))
    }

    @Test
    fun sentenceSimilarity_exactWithDifferentPunctuation_returns100() {
        assertEquals(
            100,
            ToneSandhiNormalizer.calculateSentenceSimilarity("今天天气很好。", "今天天气很好")
        )
    }

    @Test
    fun sentenceSimilarity_resilientToInsertedCharacter() {
        val score = ToneSandhiNormalizer.calculateSentenceSimilarity("我今天去学校", "我今天啊去学校")
        assertTrue("Expected high score (>80) for single inserted char, got $score", score > 80)
    }

    @Test
    fun sentenceSimilarity_nullOrBlank_returns0() {
        assertEquals(0, ToneSandhiNormalizer.calculateSentenceSimilarity("你好世界", null))
        assertEquals(0, ToneSandhiNormalizer.calculateSentenceSimilarity("你好世界", ""))
        assertEquals(0, ToneSandhiNormalizer.calculateSentenceSimilarity("。", "你好"))
    }

    @Test
    fun levenshteinDistance_basicCases() {
        assertEquals(0, ToneSandhiNormalizer.levenshteinDistance("你好", "你好"))
        assertEquals(1, ToneSandhiNormalizer.levenshteinDistance("你好", "你啊"))
        assertEquals(1, ToneSandhiNormalizer.levenshteinDistance("你好", "你很好"))
        assertEquals(2, ToneSandhiNormalizer.levenshteinDistance("", "你好"))
    }
}
