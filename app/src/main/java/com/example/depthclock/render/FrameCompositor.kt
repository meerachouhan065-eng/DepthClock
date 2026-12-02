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
 * Draw order: 1) background  2) clock (glass ya solid)  3) subject cutout.
 * Images screen size par ek baar "fit" hoti hain (halving se, taaki patli lines dotted na hon) aur cache hoti hain.
 */
class FrameCompositor(private val ctx: Context) {
    private val S = 4   // blur bitmap 1/4 resolution par

    private val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint()
    private val datePaint = Paint()
    private val glass = GlassRenderer()

    private var bgFit: Bitmap? = null
    private var bgFitKey = ""
    private var fgFit: Bitmap? = null
    private var fgFitKey = ""
    private var blurSmall: Bitmap? = null
    private var blurKey = ""

    /** Center-crop to w x h; bade downscale ko 2x steps mein karta hai (box-average jaisa), phir final bilinear. */
    private fun fitBitmap(src: Bitmap, w: Int, h: Int): Bitmap {
        var cs = max(w / src.width.toFloat(), h / src.height.toFloat())
        var cur = src
        while (cs < 0.5f) {
            val nw = max(1, cur.width / 2)
            val nh = max(1, cur.height / 2)
            val next = Bitmap.createScaledBitmap(cur, nw, nh, true)
            if (cur !== src) cur.recycle()
            cur = next
            cs *= 2f
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val m = Matrix()
        m.postScale(cs, cs)
        m.postTranslate((w - cur.width * cs) / 2f, (h - cur.height * cs) / 2f)
        Canvas(out).drawBitmap(cur, m, imgPaint)
        if (cur !== src) cur.recycle()
        return out
    }

    private fun bgFitted(bg: Bitmap, w: Int, h: Int): Bitmap {
        val key = "${System.identityHashCode(bg)}:${bg.width}x${bg.height}:$w:$h"
        val c = bgFit
        if (c != null && key == bgFitKey) return c
        val out = fitBitmap(bg, w, h)
        bgFit = out; bgFitKey = key
        return out
    }

    private fun fgFitted(fg: Bitmap, w: Int, h: Int): Bitmap {
        val key = "${System.identityHashCode(fg)}:${fg.width}x${fg.height}:$w:$h"
        val c = fgFit
        if (c != null && key == fgFitKey) return c
        val out = fitBitmap(fg, w, h)
        fgFit = out; fgFitKey = key
        return out
    }

    fun draw(c: Canvas, w: Int, h: Int, bg: Bitmap?, fg: Bitmap?, cfg: ClockCfg, now: Date = Date()) {
        c.drawColor(Color.BLACK)
        val bgF = bg?.let { bgFitted(it, w, h) }
        if (bgF != null) c.drawBitmap(bgF, 0f, 0f, null)
        drawClock(c, w, h, bgF, bg, cfg, now)
        if (fg != null) c.drawBitmap(fgFitted(fg, w, h), 0f, 0f, null)
    }

    private fun blurred(bgF: Bitmap, bgSrc: Bitmap, w: Int, h: Int, cfg: ClockCfg): Bitmap {
        val sw = max(1, w / S)
        val sh = max(1, h / S)
        val r = max(0, (cfg.blur * 0.015f * h / S).roundToInt())
        val key = "${System.identityHashCode(bgSrc)}:$w:$h:$r"
        val cached = blurSmall
        if (cached != null && key == blurKey) return cached
        val small = Bitmap.createScaledBitmap(bgF, sw, sh, true)
        val out = if (r >= 1) BlurUtil.boxBlur(small, r) else small
        blurSmall = out
        blurKey = key
        return out
    }

    private fun drawClock(c: Canvas, w: Int, h: Int, bgF: Bitmap?, bgSrc: Bitmap?, cfg: ClockCfg, now: Date) {
        val layout = ClockLayoutEngine.build(ctx, w, h, cfg, now, textPaint, datePaint)
        val useGlass = cfg.glass && bgF != null && bgSrc != null
        if (useGlass) {
            glass.draw(c, w, h, layout, cfg, textPaint, blurred(bgF!!, bgSrc!!, w, h, cfg))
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
