package com.example.hanzihoeren.logic.analysis

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterEvaluatorTest {

    private fun balancedStrokes(count: Int, size: Float = 100f): List<Stroke> {
        val strokes = mutableListOf<Stroke>()
        for (i in 0 until count) {
            val y = if (count == 1) 0f else (size * i) / (count - 1).coerceAtLeast(1)
            strokes.add(
                Stroke(
                    listOf(
                        Offset(0f, y),
                        Offset(size * 0.33f, y),
                        Offset(size * 0.66f, y),
                        Offset(size, y)
                    )
                )
            )
        }
        return strokes
    }

    @Test
    fun evaluate_emptyStrokes_returns0() {
        assertEquals(0, CharacterEvaluator.evaluate(emptyList(), "好"))
    }

    @Test
    fun evaluate_tooFewPoints_returns20() {
        val strokes = listOf(Stroke(listOf(Offset(0f, 0f), Offset(10f, 10f))))
        assertEquals(20, CharacterEvaluator.evaluate(strokes, "一"))
    }

    @Test
    fun evaluate_tinyBoundingBox_returns30() {
        val strokes = listOf(
            Stroke(List(6) { i -> Offset(i * 2f, i * 2f) })
        )
        assertEquals(30, CharacterEvaluator.evaluate(strokes, "口"))
    }

    @Test
    fun evaluate_balancedSquare_withinStrokeRange_returns100() {
        assertEquals(100, CharacterEvaluator.evaluate(balancedStrokes(count = 4), "好"))
    }

    @Test
    fun evaluate_extremeAspectRatio_penalizesScoreBelowBalanced() {
        val flat = listOf(
            Stroke(
                listOf(
                    Offset(0f, 0f),
                    Offset(100f, 10f),
                    Offset(200f, 20f),
                    Offset(300f, 35f),
                    Offset(400f, 40f)
                )
            )
        )
        val balancedScore = CharacterEvaluator.evaluate(balancedStrokes(4), "好")
        val flatScore = CharacterEvaluator.evaluate(flat, "一")
        assertTrue("Expected flat ($flatScore) < balanced ($balancedScore)", flatScore < balancedScore)
    }

    @Test
    fun evaluate_moreThan15Strokes_penalizesScoreBelowBalanced() {
        val balancedScore = CharacterEvaluator.evaluate(balancedStrokes(4), "好")
        val manyStrokesScore = CharacterEvaluator.evaluate(balancedStrokes(16), "繁")
        assertTrue(
            "Expected 16 strokes ($manyStrokesScore) < 4 strokes ($balancedScore)",
            manyStrokesScore < balancedScore
        )
    }

    @Test
    fun evaluate_closedScribbleLoop_scoresLowerThanCleanDirectionalStroke() {
        val loop = listOf(
            Stroke(
                listOf(
                    Offset(0f, 0f),
                    Offset(100f, 0f),
                    Offset(100f, 100f),
                    Offset(0f, 100f),
                    Offset(0f, 2f),
                    Offset(98f, 2f),
                    Offset(98f, 98f),
                    Offset(2f, 98f),
                    Offset(0f, 0f)
                )
            )
        )
        val clean = balancedStrokes(2)
        assertTrue(
            "Expected loop direction score < clean direction score",
            CharacterEvaluator.evaluateDirectionalFlow(loop) <
                CharacterEvaluator.evaluateDirectionalFlow(clean)
        )
    }

    @Test
    fun resample_producesRequestedCountAndPreservesEndpoints() {
        val input = listOf(Offset(0f, 0f), Offset(10f, 0f), Offset(100f, 0f))
        val resampled = CharacterEvaluator.resample(input, sampleCount = 11)
        assertEquals(11, resampled.size)
        assertEquals(0f, resampled.first().x, 0.01f)
        assertEquals(100f, resampled.last().x, 0.01f)
        assertEquals(50f, resampled[5].x, 0.5f)
    }
}
