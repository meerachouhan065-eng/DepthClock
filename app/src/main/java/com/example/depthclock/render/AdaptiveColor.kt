package com.example.depthclock.render

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import com.example.depthclock.data.ClockCfg

/** Samples only unobscured pixels inside the clock area, then picks a readable clock color. */
object AdaptiveColor {
    data class Result(val text: Int, val tint: Int)

    fun analyze(bg: Bitmap?, fg: Bitmap?, bounds: RectF, cfg: ClockCfg): Result {
        if (bg == null) return Result(Color.WHITE, cfg.tint)
        val x0 = bounds.left.toInt().coerceIn(0, bg.width - 1)
        val y0 = bounds.top.toInt().coerceIn(0, bg.height - 1)
        val x1 = bounds.right.toInt().coerceIn(x0 + 1, bg.width)
        val y1 = bounds.bottom.toInt().coerceIn(y0 + 1, bg.height)
        val step = maxOf(1, maxOf(x1 - x0, y1 - y0) / 64)
        var sum = 0.0; var count = 0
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
                    sum += (0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)) / 255.0
                    count++
                }
                x += step
            }
            y += step
        }
        val light = count > 0 && sum / count > 0.48
        return if (light) Result(Color.BLACK, 0xFF55505F.toInt())
        else Result(Color.WHITE, 0xFFB9B4F0.toInt())
    }
}
