package com.example.depthclock.render

import android.content.Context
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.example.depthclock.data.ClockCfg
import com.example.depthclock.fonts.FontCatalog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ClockLayout(
    val lines: List<Line>,
    val bounds: RectF,      // sirf digits ka bounding box
    val textSize: Float,
    val date: List<Line>?
) {
    class Line(val text: String, val x: Float, val baseline: Float)
}

/** Solid aur glass dono renderer yahi layout use karte hain, isliye position same rehti hai. */
object ClockLayoutEngine {

    fun build(
        ctx: Context, w: Int, h: Int, cfg: ClockCfg, now: Date,
        paint: Paint, datePaint: Paint
    ): ClockLayout {
        val loc = Locale.getDefault()
        val hh = SimpleDateFormat(if (cfg.h24) "HH" else "hh", loc).format(now)
        val mm = SimpleDateFormat("mm", loc).format(now)
        val size = cfg.size * h
        val cx = cfg.x * w
        val cy = cfg.y * h

        paint.reset()
        paint.isAntiAlias = true
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size
        paint.letterSpacing = cfg.letterSpacing
        FontCatalog.apply(ctx, paint, cfg)

        val r = Rect()
        paint.getTextBounds("0", 0, 1, r)
        val digitH = r.height().toFloat()

        if (cfg.face == 1) {
            val row = size * cfg.lineSpacing
            val gap = size * cfg.uiDigitGap
            val columnOffset = size * cfg.uiColumnVerticalGap * 0.5f
            val positions = listOf(
                Triple(hh[0].toString(), cx - gap * 0.5f, cy - row * 0.5f + columnOffset),
                Triple(hh[1].toString(), cx + gap * 0.5f, cy - row * 0.5f - columnOffset),
                Triple(mm[0].toString(), cx - gap * 0.5f, cy + row * 0.5f + columnOffset),
                Triple(mm[1].toString(), cx + gap * 0.5f, cy + row * 0.5f - columnOffset)
            )
            val lines = ArrayList<ClockLayout.Line>()
            val bounds = RectF()
            val tb = Rect()
            positions.forEachIndexed { i, (text, x, centerY) ->
                val baseline = centerY + digitH / 2f
                lines.add(ClockLayout.Line(text, x, baseline))
                paint.getTextBounds(text, 0, text.length, tb)
                val half = paint.measureText(text) / 2f
                val rf = RectF(x - half + tb.left, baseline + tb.top, x - half + tb.right, baseline + tb.bottom)
                if (i == 0) bounds.set(rf) else bounds.union(rf)
            }
            configureDatePaint(ctx, datePaint, cfg, size)
            val dateX = bounds.left + size * cfg.dateOffsetX
            val firstBaseline = bounds.top + size * cfg.dateOffsetY
            val date = dateLines(now, loc, dateX, firstBaseline, datePaint, cfg)
            return ClockLayout(lines, bounds, size, date)
        }

        if (cfg.face == 2) {
            val fluxSize = size * 1.12f
            paint.textSize = fluxSize
            val fluxDigitBounds = Rect()
            paint.getTextBounds("0", 0, 1, fluxDigitBounds)
            val fluxDigitH = fluxDigitBounds.height().toFloat()
            val texts = listOf(hh, mm)
            val pitch = fluxSize * cfg.lineSpacing
            val lines = ArrayList<ClockLayout.Line>()
            val bounds = RectF()
            val tb = Rect()
            texts.forEachIndexed { i, text ->
                val lineCy = cy + (i - (texts.size - 1) / 2f) * pitch
                val baseline = lineCy + fluxDigitH / 2f
                lines.add(ClockLayout.Line(text, cx, baseline))
                paint.getTextBounds(text, 0, text.length, tb)
                val start = cx - paint.measureText(text) / 2f
                val rect = RectF(start + tb.left, baseline + tb.top, start + tb.right, baseline + tb.bottom)
                if (i == 0) bounds.set(rect) else bounds.union(rect)
            }

            datePaint.reset()
            datePaint.isAntiAlias = true
            FontCatalog.apply(ctx, datePaint, cfg.copy(weight = 600))
            datePaint.textSize = size * cfg.dateScale
            datePaint.letterSpacing = 0.14f
            datePaint.textAlign = Paint.Align.CENTER
            val date = if (cfg.showDate) {
                val dateText = SimpleDateFormat("EEE · MMM dd", loc).format(now).uppercase(loc)
                listOf(ClockLayout.Line(
                    dateText,
                    cx + size * cfg.dateOffsetX,
                    bounds.top + size * cfg.dateOffsetY
                ))
            } else null
            return ClockLayout(lines, bounds, fluxSize, date)
        }

        val texts = if (cfg.stacked) listOf(hh, mm) else listOf("$hh:$mm")
        val n = texts.size
        val pitch = size * cfg.lineSpacing

        val lines = ArrayList<ClockLayout.Line>()
        val bounds = RectF()
        val tb = Rect()
        for (i in 0 until n) {
            val t = texts[i]
            val lineCy = cy + (i - (n - 1) / 2f) * (if (n > 1) pitch else 0f)
            val baseline = lineCy + digitH / 2f
            lines.add(ClockLayout.Line(t, cx, baseline))
            paint.getTextBounds(t, 0, t.length, tb)
            val start = cx - paint.measureText(t) / 2f
            val rf = RectF(start + tb.left, baseline + tb.top, start + tb.right, baseline + tb.bottom)
            if (i == 0) bounds.set(rf) else bounds.union(rf)
        }

        configureDatePaint(ctx, datePaint, cfg, size)
        val dateX = bounds.left + size * cfg.dateOffsetX
        val firstBaseline = bounds.top + size * cfg.dateOffsetY
        val date = dateLines(now, loc, dateX, firstBaseline, datePaint, cfg)
        return ClockLayout(lines, bounds, size, date)
    }

    private fun configureDatePaint(ctx: Context, paint: Paint, cfg: ClockCfg, size: Float) {
        paint.reset()
        paint.isAntiAlias = true
        paint.textAlign = Paint.Align.LEFT
        paint.letterSpacing = 0f
        FontCatalog.apply(ctx, paint, cfg.copy(weight = 600))
        paint.textSize = size * cfg.dateScale
    }

    private fun dateLines(
        now: Date, locale: Locale, x: Float, firstBaseline: Float, paint: Paint, cfg: ClockCfg
    ): List<ClockLayout.Line>? {
        if (!cfg.showDate) return null
        val format = cfg.dateFormat.coerceIn(0, 2)
        val firstPattern = when (format) {
            0 -> "MM/dd"
            1 -> "EEE, MMM d"
            else -> "EEE MM/dd"
        }
        val first = ClockLayout.Line(SimpleDateFormat(firstPattern, locale).format(now), x, firstBaseline)
        if (format != 0) return listOf(first)
        val second = ClockLayout.Line(
            SimpleDateFormat("EEE", locale).format(now), x, firstBaseline + paint.textSize * 1.1f
        )
        return listOf(first, second)
    }
}
