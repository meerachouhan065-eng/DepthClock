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
            datePaint.reset()
            datePaint.isAntiAlias = true
            datePaint.textAlign = Paint.Align.LEFT
            datePaint.textSize = size * cfg.dateScale
            datePaint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            val date = if (cfg.showDate) {
                val dateX = bounds.left + size * cfg.dateOffsetX
                val firstBaseline = bounds.top + size * cfg.dateOffsetY
                val dateText = datePaint.textSize
                listOf(
                    ClockLayout.Line(SimpleDateFormat("MM/dd", loc).format(now), dateX, firstBaseline),
                    ClockLayout.Line(SimpleDateFormat("EEE", loc).format(now), dateX, firstBaseline + dateText * 1.1f)
                )
            } else null
            return ClockLayout(lines, bounds, size, date)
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

        var date: List<ClockLayout.Line>? = null
        datePaint.reset()
        datePaint.isAntiAlias = true
        datePaint.textAlign = Paint.Align.LEFT
        datePaint.textSize = size * cfg.dateScale
        datePaint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        if (cfg.showDate) {
            val dateX = bounds.left + size * cfg.dateOffsetX
            val firstBaseline = bounds.top + size * cfg.dateOffsetY
            val dateText = datePaint.textSize
            date = listOf(
                ClockLayout.Line(SimpleDateFormat("MM/dd", loc).format(now), dateX, firstBaseline),
                ClockLayout.Line(SimpleDateFormat("EEE", loc).format(now), dateX, firstBaseline + dateText * 1.1f)
            )
        }
        return ClockLayout(lines, bounds, size, date)
    }
}
