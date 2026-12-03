package com.example.depthclock.render

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import com.example.depthclock.data.ClockCfg

/** Samples only unobscured pixels inside the clock area, then picks a readable clock color. */
object AdaptiveColor {
    data class Result(val text: Int, val tint: Int)

    fun analyze(bg: Bitmap?, fg: Bitmap?, bounds: RectF, cfg: ClockCfg, offsetX: Int = 0, offsetY: Int = 0): Result {
        if (bg == null) return Result(Color.WHITE, cfg.tint)
        val x0 = (bounds.left.toInt() + offsetX).coerceIn(0, bg.width - 1)
        val y0 = (bounds.top.toInt() + offsetY).coerceIn(0, bg.height - 1)
        val x1 = (bounds.right.toInt() + offsetX).coerceIn(x0 + 1, bg.width)
        val y1 = (bounds.bottom.toInt() + offsetY).coerceIn(y0 + 1, bg.height)
        val step = maxOf(1, maxOf(x1 - x0, y1 - y0) / 64)
        var sum = 0.0; var count = 0
        val histogram = IntArray(256)
        val bgRow = IntArray(x1 - x0)
        val fgRow = if (fg != null && fg.width == bg.width && fg.height == bg.height) IntArray(x1 - x0) else null
        var y = y0
        while (y < y1) {
            bg.getPixels(bgRow, 0, bgRow.size, x0, y, bgRow.size, 1)
            if (fgRow != null) fg!!.getPixels(fgRow, 0, fgRow.size, x0, y, fgRow.size, 1)
            var x = x0
            while (x < x1) {
                val i = x - x0
                if (fgRow == null || Color.alpha(fgRow[i]) < 48) {
                    val c = bgRow[i]
                    val l = ((0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)).toInt()).coerceIn(0, 255)
                    sum += l / 255.0
                    histogram[l]++
                    count++
                }
                x += step
            }
            y += step
        }
        if (count == 0) return Result(Color.WHITE, 0xFFB9B4F0.toInt())
        fun percentile(target: Float): Float {
            val at = (count * target).toInt().coerceIn(0, count - 1)
            var seen = 0
            for (i in histogram.indices) {
                seen += histogram[i]
                if (seen > at) return i / 255f
            }
            return 0.5f
        }
        val darkArea = percentile(0.10f)
        val lightArea = percentile(0.90f)
        val blackContrast = (lightArea + 0.05f) / 0.05f
        val whiteContrast = 1.05f / (darkArea + 0.05f)
        val light = blackContrast >= whiteContrast
        return if (light) Result(Color.BLACK, 0xFF55505F.toInt())
        else Result(Color.WHITE, 0xFFB9B4F0.toInt())
    }
}
