package com.example.depthclock.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.example.depthclock.data.ClockCfg
import java.util.Date
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Draw order (jaisa spec mein hai): 1) background  2) clock (glass ya solid)  3) subject cutout.
 * Preview aur live wallpaper dono yahi use karte hain.
 */
class FrameCompositor(private val ctx: Context) {
    private val S = 4   // blur bitmap 1/4 resolution par

    private val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint()
    private val datePaint = Paint()
    private val glass = GlassRenderer()

    private var blurSmall: Bitmap? = null
    private var blurKey = ""

    private fun centerCrop(b: Bitmap, w: Int, h: Int): Matrix {
        val s = max(w / b.width.toFloat(), h / b.height.toFloat())
        return Matrix().apply {
            postScale(s, s)
            postTranslate((w - b.width * s) / 2f, (h - b.height * s) / 2f)
        }
    }

    fun draw(c: Canvas, w: Int, h: Int, bg: Bitmap?, fg: Bitmap?, cfg: ClockCfg, now: Date = Date()) {
        c.drawColor(Color.BLACK)
        if (bg != null) c.drawBitmap(bg, centerCrop(bg, w, h), imgPaint)
        drawClock(c, w, h, bg, cfg, now)
        if (fg != null) c.drawBitmap(fg, centerCrop(fg, w, h), imgPaint)
    }

    private fun blurred(bg: Bitmap, w: Int, h: Int, cfg: ClockCfg): Bitmap {
        val sw = max(1, w / S)
        val sh = max(1, h / S)
        val r = max(0, (cfg.blur * 0.015f * h / S).roundToInt())
        val key = "${System.identityHashCode(bg)}:${bg.width}x${bg.height}:$w:$h:$r"
        val cached = blurSmall
        if (cached != null && key == blurKey) return cached
        val small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        Canvas(small).drawBitmap(bg, centerCrop(bg, sw, sh), imgPaint)
        val out = if (r >= 1) BlurUtil.boxBlur(small, r) else small
        blurSmall = out
        blurKey = key
        return out
    }

    private fun drawClock(c: Canvas, w: Int, h: Int, bg: Bitmap?, cfg: ClockCfg, now: Date) {
        val layout = ClockLayoutEngine.build(ctx, w, h, cfg, now, textPaint, datePaint)
        val useGlass = cfg.glass && bg != null
        if (useGlass) {
            glass.draw(c, w, h, layout, cfg, textPaint, blurred(bg!!, w, h, cfg))
        } else {
            textPaint.color = cfg.color
            for (l in layout.lines) c.drawText(l.text, l.x, l.baseline, textPaint)
        }
        val date = layout.date
        if (date != null) {
            datePaint.color = if (useGlass) Color.argb(235, 255, 255, 255) else cfg.color
            c.drawText(date.text, date.x, date.baseline, datePaint)
        }
    }
}
