package com.example.depthclock.render

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.sqrt

/** Picks a low-clutter clock area while preserving a modest subject-over-clock depth overlap. */
object ClockPositionSolver {
    enum class Zone { TOP_LEFT, TOP_CENTER, TOP_RIGHT, MID_LEFT }

    data class Result(
        val zone: Zone,
        val box: RectF,
        val x: Float,
        val y: Float,
        val scale: Float,
        val overlap: Float,
        val score: Float,
        val textColor: Int,
        val isDepthEnabled: Boolean
    )

    /**
     * faceBounds and mask must correspond to the original center-cropped wallpaper bitmap.
     * Candidate boxes are measured in the target screen's pixel coordinates.
     */
    fun findBestClockSpot(
        wallpaper: Bitmap,
        subjectMask: Bitmap,
        faceBounds: List<Rect>,
        screenWidth: Int,
        screenHeight: Int,
        clockWidth: Int = (screenWidth * 0.44f).toInt(),
        clockHeight: Int = (screenHeight * 0.30f).toInt()
    ): Result {
        require(screenWidth > 0 && screenHeight > 0)
        val bw = clockWidth.coerceIn(1, screenWidth)
        val bh = clockHeight.coerceIn(1, (screenHeight * 0.45f).toInt().coerceAtLeast(1))
        val candidates = listOf(
            candidate(Zone.TOP_LEFT, 0.25f, 0.20f, bw, bh, screenWidth, screenHeight),
            candidate(Zone.TOP_CENTER, 0.50f, 0.20f, bw, bh, screenWidth, screenHeight),
            candidate(Zone.TOP_RIGHT, 0.75f, 0.20f, bw, bh, screenWidth, screenHeight),
            candidate(Zone.MID_LEFT, 0.25f, 0.35f, bw, bh, screenWidth, screenHeight)
        )

        val scored = candidates.map { box ->
            val blockedByFace = faceBounds.any { face ->
                val screenFace = sourceRectToScreen(face, wallpaper, screenWidth, screenHeight)
                val padX = screenFace.width() * 0.15f
                val padY = screenFace.height() * 0.15f
                box.rect.intersects(screenFace.left - padX, screenFace.top - padY,
                    screenFace.right + padX, screenFace.bottom + padY)
            }
            val overlap = subjectOverlap(subjectMask, box, screenWidth, screenHeight)
            val (simplicity, meanLuminance) = backgroundStats(wallpaper, box, screenWidth, screenHeight)
            val depthScore = when {
                overlap in 0.10f..0.25f -> 50f
                overlap < 0.10f -> 20f
                overlap > 0.30f -> -50f
                else -> 0f
            }
            val score = if (blockedByFace) -9999f else depthScore + simplicity
            Scored(box, overlap, simplicity, meanLuminance, score)
        }

        // Dense subjects may cover every candidate; keep readability by drawing clock above the cutout.
        if (scored.all { it.overlap > 0.30f }) {
            return result(scored.first { it.box.zone == Zone.TOP_CENTER }, 0.85f, false)
        }
        val best = scored.filter { it.score > -9999f }.maxByOrNull { it.score }
            ?: scored.first { it.box.zone == Zone.TOP_CENTER }
        return result(best, if (best.overlap > 0.30f) 0.85f else 1f, best.overlap <= 0.30f)
    }

    private data class Candidate(val zone: Zone, val rect: RectF)
    private data class Scored(val box: Candidate, val overlap: Float, val simplicity: Float, val meanLuminance: Float, val score: Float)

    private fun candidate(zone: Zone, cx: Float, cy: Float, w: Int, h: Int, sw: Int, sh: Int): Candidate {
        val hh = minOf(h, (sh * 0.45f).toInt()).toFloat()
        val ww = minOf(w, sw).toFloat()
        val left = (cx * sw - ww / 2f).coerceIn(0f, sw - ww.toFloat())
        val top = (cy * sh - hh / 2f).coerceIn(0f, sh * 0.45f - hh)
        val r = RectF(left, top, left + ww, top + hh)
        return Candidate(zone, r)
    }

    private fun result(s: Scored, scale: Float, depth: Boolean): Result {
        val r = s.box.rect
        val color = if (s.meanLuminance < 0.48f) 0xFFF0F2F5.toInt() else Color.BLACK
        return Result(s.box.zone, RectF(r), r.centerX(), r.centerY(), scale, s.overlap,
            s.score, color, depth)
    }

    private fun screenToSource(x: Float, y: Float, bitmap: Bitmap, sw: Int, sh: Int): Pair<Int, Int> {
        val scale = max(sw / bitmap.width.toFloat(), sh / bitmap.height.toFloat())
        val cropX = (bitmap.width * scale - sw) * 0.5f
        val cropY = (bitmap.height * scale - sh) * 0.5f
        return (((x + cropX) / scale).toInt().coerceIn(0, bitmap.width - 1)) to
            (((y + cropY) / scale).toInt().coerceIn(0, bitmap.height - 1))
    }

    private fun sourceRectToScreen(r: Rect, bitmap: Bitmap, sw: Int, sh: Int): RectF {
        val scale = max(sw / bitmap.width.toFloat(), sh / bitmap.height.toFloat())
        val cropX = (bitmap.width * scale - sw) * 0.5f
        val cropY = (bitmap.height * scale - sh) * 0.5f
        return RectF(r.left * scale - cropX, r.top * scale - cropY,
            r.right * scale - cropX, r.bottom * scale - cropY)
    }

    private fun subjectOverlap(mask: Bitmap, box: Candidate, sw: Int, sh: Int): Float {
        val r = box.rect
        val steps = 32
        var covered = 0
        for (gy in 0 until steps) for (gx in 0 until steps) {
            val x = r.left + (gx + 0.5f) * r.width() / steps
            val y = r.top + (gy + 0.5f) * r.height() / steps
            val (sx, sy) = screenToSource(x, y, mask, sw, sh)
            if (Color.alpha(mask.getPixel(sx, sy)) > 48) covered++
        }
        return covered.toFloat() / (steps * steps)
    }

    private fun backgroundStats(bitmap: Bitmap, box: Candidate, sw: Int, sh: Int): Pair<Float, Float> {
        val r = box.rect
        val steps = 24
        var sum = 0.0
        var sum2 = 0.0
        val total = steps * steps
        for (gy in 0 until steps) for (gx in 0 until steps) {
            val x = r.left + (gx + 0.5f) * r.width() / steps
            val y = r.top + (gy + 0.5f) * r.height() / steps
            val (sx, sy) = screenToSource(x, y, bitmap, sw, sh)
            val c = bitmap.getPixel(sx, sy)
            val l = (0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)) / 255.0
            sum += l
            sum2 += l * l
        }
        val variance = (sum2 / total - (sum / total) * (sum / total)).coerceAtLeast(0.0)
        val stdDev = sqrt(variance).toFloat()
        val mean = (sum / total).toFloat()
        val simplicity = (30f * (1f - stdDev / 0.5f)).coerceIn(0f, 30f)
        return simplicity to mean
    }
}
