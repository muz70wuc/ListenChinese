package com.example.hanzihoeren.logic.analysis

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class CharacterEvaluatorTest {

    private fun squareStrokes(count: Int, width: Float = 100f, height: Float = 100f): List<Stroke> {
        val strokes = mutableListOf<Stroke>()
        for (i in 0 until count) {
            val y = if (count == 1) 0f else (height * i) / (count - 1).coerceAtLeast(1)
            strokes.add(
                Stroke(
                    listOf(
                        Offset(0f, y),
                        Offset(width / 2f, if (i == 0) 0f else height),
                        Offset(width, y)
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
        assertEquals(100, CharacterEvaluator.evaluate(squareStrokes(count = 4), "好"))
    }

    @Test
    fun evaluate_extremeAspectRatio_penalizesRatioScore() {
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
        // ratioScore = 60, strokeCountScore = 100 -> 60*0.4 + 100*0.6 = 84
        assertEquals(84, CharacterEvaluator.evaluate(flat, "一"))
    }

    @Test
    fun evaluate_moreThan15Strokes_penalizesStrokeScore() {
        // ratioScore = 100, strokeCountScore = 70 -> 100*0.4 + 70*0.6 = 82
        assertEquals(82, CharacterEvaluator.evaluate(squareStrokes(count = 16), "繁"))
    }
}
