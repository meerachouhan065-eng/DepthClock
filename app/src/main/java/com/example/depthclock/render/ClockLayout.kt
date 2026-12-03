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
    val date: Line?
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
            val chars = "$hh$mm"
            val col = size * cfg.uiColumnGap
            val row = size * cfg.lineSpacing
            val leftX = cx - col * 0.5f
            val rightX = cx + col * 0.5f
            val topY = cy - row * 0.5f
            val bottomY = cy + row * 0.5f
            val positions = listOf(
                Triple(chars[0].toString(), leftX, topY + size * cfg.uiLeftDrop),
                Triple(chars[1].toString(), leftX, bottomY + size * cfg.uiLeftDrop),
                Triple(chars[2].toString(), rightX, topY),
                Triple(chars[3].toString(), rightX, bottomY)
            )
            val lines = ArrayList<ClockLayout.Line>()
            val bounds = RectF()
            val tb = Rect()
            positions.forEachIndexed { i, (text, x, centerY) ->
                val baseline = centerY + digitH / 2f
                lines.add(ClockLayout.Line(text, x, baseline))
                paint.getTextBounds(text, 0, text.length, tb)
                val half = paint.measureText(text) / 2f
                val rf = RectF(x - half + tb.left, baseline + tb.top, x + half + tb.right, baseline + tb.bottom)
                if (i == 0) bounds.set(rf) else bounds.union(rf)
            }
            datePaint.reset()
            datePaint.isAntiAlias = true
            datePaint.textAlign = Paint.Align.CENTER
            datePaint.textSize = size * cfg.dateScale
            FontCatalog.apply(ctx, datePaint, cfg)
            val date = if (cfg.showDate) ClockLayout.Line(
                SimpleDateFormat("MM/dd", loc).format(now), leftX, bounds.top + size * cfg.dateOffsetY
            ) else null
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

        var date: ClockLayout.Line? = null
        datePaint.reset()
        datePaint.isAntiAlias = true
        datePaint.textAlign = Paint.Align.CENTER
        datePaint.textSize = size * cfg.dateScale
        FontCatalog.apply(ctx, datePaint, cfg)
        if (cfg.showDate) {
            val d = SimpleDateFormat("EEE, d MMM", loc).format(now)
            date = ClockLayout.Line(d, cx, bounds.top + size * cfg.dateOffsetY)
        }
        return ClockLayout(lines, bounds, size, date)
    }
}
