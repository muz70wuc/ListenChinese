package com.example.hanzihoeren.logic.analysis

import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot

/** A single continuous drag gesture captured from the Tianzige drawing canvas. */
data class Stroke(val points: List<Offset>)

/**
 * Handwriting quality heuristic scoring drawn strokes across four normalized signals:
 * bounding-box aspect ratio (30 %), stroke count (30 %), arc-length-resampled stroke
 * directional flow (25 %), and spatial coverage balance (15 %).
 *
 * Note: Full shape/stroke-order matching against [targetCharacter] still requires vector
 * reference data (e.g. MakeMeAHanzi), which is not bundled in this offline APK.
 */
object CharacterEvaluator {
    private const val RESAMPLE_POINTS = 16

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

        val strokeCountScore = when (strokes.size) {
            in 1..15 -> 100
            else -> 70
        }

        val directionScore = evaluateDirectionalFlow(strokes)
        val coverageScore = evaluateSpatialCoverage(allPoints, minX, minY, width, height)

        val combined = ratioScore * 0.30 +
            strokeCountScore * 0.30 +
            directionScore * 0.25 +
            coverageScore * 0.15
        return combined.toInt().coerceIn(30, 100)
    }

    /**
     * Resamples a stroke to [sampleCount] evenly spaced points along its arc length so
     * fast and slow drags contribute equally.
     */
    internal fun resample(points: List<Offset>, sampleCount: Int = RESAMPLE_POINTS): List<Offset> {
        if (points.size < 2 || sampleCount < 2) return points
        val totalLength = pathLength(points)
        if (totalLength <= 1e-3f) return List(sampleCount) { points.first() }

        val interval = totalLength / (sampleCount - 1)
        val result = mutableListOf(points.first())
        var accumulated = 0f
        var prev = points.first()
        var idx = 1

        while (idx < points.size && result.size < sampleCount) {
            val curr = points[idx]
            val seg = hypot(curr.x - prev.x, curr.y - prev.y)
            if (seg <= 1e-5f) {
                idx++
                continue
            }
            if (accumulated + seg >= interval) {
                val t = ((interval - accumulated) / seg).coerceIn(0f, 1f)
                val interpolated = Offset(
                    prev.x + t * (curr.x - prev.x),
                    prev.y + t * (curr.y - prev.y)
                )
                result.add(interpolated)
                prev = interpolated
                accumulated = 0f
            } else {
                accumulated += seg
                prev = curr
                idx++
            }
        }
        while (result.size < sampleCount) {
            result.add(points.last())
        }
        return result
    }

    /**
     * Scores whether strokes travel cleanly from start to end rather than scribbling in circles.
     * Straightness = displacement / arcLength (1.0 for straight strokes, ~0.0 for tight loops).
     */
    internal fun evaluateDirectionalFlow(strokes: List<Stroke>): Int {
        val valid = strokes.filter { it.points.size >= 2 }
        if (valid.isEmpty()) return 0

        val scores = valid.map { stroke ->
            val sampled = resample(stroke.points)
            val length = pathLength(sampled)
            if (length < 5f) return@map 40.0
            val start = sampled.first()
            val end = sampled.last()
            val displacement = hypot(end.x - start.x, end.y - start.y)
            val straightness = (displacement / length).coerceIn(0f, 1f)
            when {
                straightness >= 0.65f -> 100.0
                straightness >= 0.35f -> 80.0
                straightness >= 0.15f -> 55.0
                else -> 30.0
            }
        }
        return scores.average().toInt()
    }

    /** Rewards points distributed across more than one quadrant of the drawn bounding box. */
    private fun evaluateSpatialCoverage(
        points: List<Offset>,
        minX: Float,
        minY: Float,
        width: Float,
        height: Float
    ): Int {
        val midX = minX + width / 2f
        val midY = minY + height / 2f
        val quadrants = points.mapTo(mutableSetOf()) { p ->
            val right = if (p.x >= midX) 1 else 0
            val bottom = if (p.y >= midY) 2 else 0
            right + bottom
        }
        return when (quadrants.size) {
            4 -> 100
            3 -> 85
            2 -> 65
            else -> 40
        }
    }

    private fun pathLength(points: List<Offset>): Float {
        var total = 0f
        for (i in 0 until points.size - 1) {
            total += hypot(points[i + 1].x - points[i].x, points[i + 1].y - points[i].y)
        }
        return total
    }
}
