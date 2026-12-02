package com.example.depthclock

import android.graphics.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max

/** Preview aur live wallpaper dono yahi function use karte hain -> jo preview mein dikhe wahi wallpaper mein. */
object ClockRenderer {
    val fontNames = listOf("Thin", "Light", "Regular", "Bold", "Condensed", "Serif", "Mono")
    private val fonts: List<Typeface> by lazy {
        listOf(
            Typeface.create("sans-serif-thin", Typeface.NORMAL),
            Typeface.create("sans-serif-light", Typeface.NORMAL),
            Typeface.create("sans-serif", Typeface.NORMAL),
            Typeface.create("sans-serif", Typeface.BOLD),
            Typeface.create("sans-serif-condensed", Typeface.BOLD),
            Typeface.SERIF,
            Typeface.MONOSPACE
        )
    }

    private val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    private fun centerCrop(b: Bitmap, w: Int, h: Int): Matrix {
        val s = max(w / b.width.toFloat(), h / b.height.toFloat())
        return Matrix().apply {
            postScale(s, s)
            postTranslate((w - b.width * s) / 2f, (h - b.height * s) / 2f)
        }
    }

    fun draw(c: Canvas, w: Int, h: Int, bg: Bitmap?, fg: Bitmap?, cfg: ClockCfg, now: Date = Date()) {
        c.drawColor(Color.BLACK)
        // 1) background layer
        if (bg != null) c.drawBitmap(bg, centerCrop(bg, w, h), imgPaint)
        // 2) clock layer (bg ke upar, subject ke neeche)
        drawClock(c, w, h, cfg, now)
        // 3) subject cutout layer — same matrix, isliye pixel-perfect align
        if (fg != null) c.drawBitmap(fg, centerCrop(fg, w, h), imgPaint)
    }

    private fun drawClock(c: Canvas, w: Int, h: Int, cfg: ClockCfg, now: Date) {
        val loc = Locale.getDefault()
        val hh = SimpleDateFormat(if (cfg.h24) "HH" else "hh", loc).format(now)
        val mm = SimpleDateFormat("mm", loc).format(now)
        val size = cfg.size * h
        textPaint.typeface = fonts[cfg.font.coerceIn(0, fonts.lastIndex)]
        textPaint.color = cfg.color
        textPaint.textSize = size

        val cx = cfg.x * w
        val cy = cfg.y * h
        val digitH = size * 0.72f
        val vOff = digitH / 2f        // baseline = centre + half digit height
        val firstBaseline: Float

        if (cfg.stacked) {
            val lineH = size * 0.95f
            firstBaseline = cy - lineH / 2f + vOff
            c.drawText(hh, cx, firstBaseline, textPaint)
            c.drawText(mm, cx, cy + lineH / 2f + vOff, textPaint)
        } else {
            firstBaseline = cy + vOff
            c.drawText("$hh:$mm", cx, firstBaseline, textPaint)
        }

        if (cfg.showDate) {
            textPaint.textSize = size * 0.22f
            val date = SimpleDateFormat("EEE, d MMM", loc).format(now)
            c.drawText(date, cx, firstBaseline - digitH - size * 0.10f, textPaint)
        }
    }
}
