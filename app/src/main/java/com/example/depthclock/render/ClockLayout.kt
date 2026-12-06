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
        val baseSize = cfg.size * h
        val stretch = cfg.stretchY.coerceIn(0.75f, 1.85f)
        val drawnSize = baseSize * stretch
        val cx = cfg.x * w
        val cy = cfg.y * h

        paint.reset()
        paint.isAntiAlias = true
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = drawnSize
        paint.textScaleX = 1f / stretch
        paint.letterSpacing = cfg.letterSpacing
        FontCatalog.apply(ctx, paint, cfg)

        if (cfg.face == 1) {
            val digitH = digitHeight(paint)
            val row = drawnSize * cfg.lineSpacing
            val gap = baseSize * cfg.uiDigitGap
            val columnOffset = drawnSize * cfg.uiColumnVerticalGap * 0.5f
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
            configureDatePaint(ctx, datePaint, cfg, baseSize * cfg.dateScale)
            val dateX = bounds.left + baseSize * cfg.dateOffsetX
            val firstBaseline = bounds.top + baseSize * cfg.dateOffsetY
            val date = dateLines(now, loc, dateX, firstBaseline, datePaint, cfg)
            return ClockLayout(lines, bounds, baseSize, date)
        }

        if (cfg.face == 2) {
            val (lines, bounds) = stackedLayout(hh, mm, cx, cy, drawnSize * 1.12f, cfg.lineSpacing, paint)
            configureDatePaint(ctx, datePaint, cfg, baseSize * cfg.dateScale)
            datePaint.textAlign = Paint.Align.CENTER
            datePaint.letterSpacing = 0.14f
            val date = oneLineDate(
                now, loc, "EEE · MMM dd", cx + baseSize * cfg.dateOffsetX,
                bounds.top + baseSize * cfg.dateOffsetY, datePaint, cfg.showDate, uppercase = true
            )
            return ClockLayout(lines, bounds, baseSize, date)
        }

        if (cfg.face == 3) {
            val (lines, bounds) = stackedLayout(hh, mm, cx, cy, drawnSize * 1.08f, cfg.lineSpacing, paint)
            configureDatePaint(ctx, datePaint, cfg, baseSize * cfg.dateScale)
            datePaint.textAlign = Paint.Align.CENTER
            datePaint.letterSpacing = 0.16f
            val date = oneLineDate(
                now, loc, "MMM dd  |  EEE", cx + baseSize * cfg.dateOffsetX,
                bounds.top + baseSize * cfg.dateOffsetY, datePaint, cfg.showDate, uppercase = true
            )
            return ClockLayout(lines, bounds, baseSize, date)
        }

        if (cfg.face == 4) {
            val texts = if (cfg.stacked) listOf(hh, mm) else listOf("$hh:$mm")
            val (lines, bounds) = textLayout(texts, cx, cy, drawnSize * 0.92f, cfg.lineSpacing, paint)
            configureDatePaint(ctx, datePaint, cfg, baseSize * cfg.dateScale)
            datePaint.textAlign = Paint.Align.CENTER
            datePaint.letterSpacing = 0.12f
            val date = oneLineDate(
                now, loc, "EEEE · MMM d", cx + baseSize * cfg.dateOffsetX,
                bounds.bottom + baseSize * 0.14f + baseSize * cfg.dateOffsetY,
                datePaint, cfg.showDate, uppercase = true
            )
            return ClockLayout(lines, bounds, baseSize, date)
        }

        if (cfg.face == 5) {
            val (lines, bounds) = stackedLayout(hh, mm, cx, cy, drawnSize * 1.18f, cfg.lineSpacing, paint)
            configureDatePaint(ctx, datePaint, cfg, baseSize * cfg.dateScale)
            datePaint.textAlign = Paint.Align.LEFT
            val date = oneLineDate(
                now, loc, "EEE MM/dd", bounds.left + baseSize * cfg.dateOffsetX,
                bounds.top + baseSize * cfg.dateOffsetY, datePaint, cfg.showDate
            )
            return ClockLayout(lines, bounds, baseSize, date)
        }

        // Apple iOS Liquid face (0): respect the stacked switch and selected date format.
        val texts = if (cfg.stacked) listOf(hh, mm) else listOf("$hh:$mm")
        val (lines, bounds) = textLayout(texts, cx, cy, drawnSize, cfg.lineSpacing, paint)
        configureDatePaint(ctx, datePaint, cfg, baseSize * cfg.dateScale)
        val dateX = bounds.left + baseSize * cfg.dateOffsetX
        val firstBaseline = bounds.top + baseSize * cfg.dateOffsetY
        val date = if (cfg.dateFormat == 1) {
            datePaint.textAlign = Paint.Align.CENTER
            oneLineDate(now, loc, "EEE, MMM d", cx + baseSize * cfg.dateOffsetX,
                firstBaseline, datePaint, cfg.showDate)
        } else {
            datePaint.textAlign = Paint.Align.LEFT
            dateLines(now, loc, dateX, firstBaseline, datePaint, cfg)
        }
        return ClockLayout(lines, bounds, baseSize, date)
    }

    private fun digitHeight(paint: Paint): Float {
        val digitBounds = Rect()
        paint.getTextBounds("0", 0, 1, digitBounds)
        return digitBounds.height().toFloat()
    }

    private fun stackedLayout(
        top: String, bottom: String, cx: Float, cy: Float, textSize: Float,
        lineSpacing: Float, paint: Paint
    ): Pair<List<ClockLayout.Line>, RectF> = textLayout(
        listOf(top, bottom), cx, cy, textSize, lineSpacing, paint
    )

    private fun textLayout(
        texts: List<String>, cx: Float, cy: Float, textSize: Float,
        lineSpacing: Float, paint: Paint
    ): Pair<List<ClockLayout.Line>, RectF> {
        paint.textSize = textSize
        val digitH = digitHeight(paint)
        val pitch = textSize * lineSpacing
        val lines = ArrayList<ClockLayout.Line>()
        val bounds = RectF()
        val textBounds = Rect()
        texts.forEachIndexed { i, text ->
            val lineCy = cy + (i - (texts.size - 1) / 2f) * (if (texts.size > 1) pitch else 0f)
            val baseline = lineCy + digitH / 2f
            lines.add(ClockLayout.Line(text, cx, baseline))
            paint.getTextBounds(text, 0, text.length, textBounds)
            val start = cx - paint.measureText(text) / 2f
            val rect = RectF(start + textBounds.left, baseline + textBounds.top,
                start + textBounds.right, baseline + textBounds.bottom)
            if (i == 0) bounds.set(rect) else bounds.union(rect)
        }
        return lines to bounds
    }

    private fun configureDatePaint(ctx: Context, paint: Paint, cfg: ClockCfg, textSize: Float) {
        paint.reset()
        paint.isAntiAlias = true
        paint.textAlign = Paint.Align.LEFT
        paint.letterSpacing = 0f
        FontCatalog.apply(ctx, paint, cfg.copy(weight = 600))
        paint.textSize = textSize
    }

    private fun oneLineDate(
        now: Date, locale: Locale, pattern: String, x: Float, baseline: Float,
        paint: Paint, showDate: Boolean, uppercase: Boolean = false
    ): List<ClockLayout.Line>? {
        if (!showDate) return null
        var text = SimpleDateFormat(pattern, locale).format(now)
        if (uppercase) text = text.uppercase(locale)
        return listOf(ClockLayout.Line(text, x, baseline))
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
