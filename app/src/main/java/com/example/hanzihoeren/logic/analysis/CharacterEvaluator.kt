package com.example.hanzihoeren.logic.analysis

import androidx.compose.ui.geometry.Offset

/** A single continuous drag gesture captured from the Tianzige drawing canvas. */
data class Stroke(val points: List<Offset>)

/**
 * Lightweight handwriting heuristic scoring drawn strokes by bounding-box aspect ratio (40 %)
 * and stroke count (60 %). Does not yet match stroke geometry against [targetCharacter].
 */
object CharacterEvaluator {
    fun evaluate(strokes: List<Stroke>, targetCharacter: String): Int {
        if (strokes.isEmpty()) return 0
        val totalPoints = strokes.sumOf { it.points.size }
        if (totalPoints < 5) return 20

        val allPoints = strokes.flatMap { it.points }
        val minX = allPoints.minOfOrNull { it.x } ?: 0f
        val maxX = allPoints.maxOfOrNull { it.x } ?: 0f
        val minY = allPoints.minOfOrNull { it.y } ?: 0f
        val maxY = allPoints.maxOfOrNull { it.y } ?: 0f

        val width = maxX - minX
        val height = maxY - minY
        if (width < 30f || height < 30f) return 30

        val aspectRatio = width / height
        val ratioScore = if (aspectRatio in 0.5f..2.0f) 100 else 60

        val strokeCountScore = when {
            strokes.size in 1..15 -> 100
            else -> 70
        }

        return ((ratioScore * 0.4 + strokeCountScore * 0.6)).toInt().coerceIn(40, 100)
    }
}
