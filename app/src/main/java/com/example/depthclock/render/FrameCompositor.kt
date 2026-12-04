package com.example.depthclock.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import com.example.depthclock.data.ClockCfg
import com.example.depthclock.grade.ImageGrade
import java.util.Date
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Layers: 1) background  2) clock (glass ya solid)  3) subject cutout.
 * Tilt: image (bg + subject) ek saath hilti hai, clock alag (ulte) -> parallax. Image ko margin ke saath
 * fit karte hain taaki kinaare khaali na dikhein. Clock layer cache hoti hai, har frame sirf translate+blit.
 */
class FrameCompositor(private val ctx: Context) {
    private val S = 4   // blur bitmap 1/4 resolution par
    private val MARGIN = 0.05f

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

    private var clockCfg: ClockCfg? = null
    private var clockMinute = -1L
    private var clockW = 0
    private var clockH = 0
    private var clockBg = ""
    private var layout: ClockLayout? = null
    private var glassDrawn = false
    private var adaptive = AdaptiveColor.Result(Color.WHITE, Color.WHITE)

    fun invalidateClock() { clockMinute = -1L }

    /** Center-crop to fw x fh; bade downscale ko 2x steps mein karta hai, phir final bilinear. */
    private fun fitBitmap(src: Bitmap, fw: Int, fh: Int, filter: ColorFilter?): Bitmap {
        var cs = max(fw / src.width.toFloat(), fh / src.height.toFloat())
        var cur = src
        while (cs < 0.5f) {
            val nw = max(1, cur.width / 2)
            val nh = max(1, cur.height / 2)
            val next = Bitmap.createScaledBitmap(cur, nw, nh, true)
            if (cur !== src) cur.recycle()
            cur = next
            cs *= 2f
        }
        val out = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888)
        val m = Matrix()
        m.postScale(cs, cs)
        m.postTranslate((fw - cur.width * cs) / 2f, (fh - cur.height * cs) / 2f)
        val p = Paint(imgPaint)
        p.colorFilter = filter
        Canvas(out).drawBitmap(cur, m, p)
        if (cur !== src) cur.recycle()
        return out
    }

    private fun bgFitted(bg: Bitmap, fw: Int, fh: Int, gKey: String, gf: ColorFilter?): Bitmap {
        val key = "${System.identityHashCode(bg)}:${bg.width}x${bg.height}:$fw:$fh:$gKey"
        val c = bgFit
        if (c != null && key == bgFitKey) return c
        val out = fitBitmap(bg, fw, fh, gf)
        bgFit = out
        bgFitKey = key
        return out
    }

    private fun fgFitted(fg: Bitmap, fw: Int, fh: Int, gKey: String, gf: ColorFilter?): Bitmap {
        val key = "${System.identityHashCode(fg)}:${fg.width}x${fg.height}:$fw:$fh:$gKey"
        val c = fgFit
        if (c != null && key == fgFitKey) return c
        val out = fitBitmap(fg, fw, fh, gf)
        fgFit = out
        fgFitKey = key
        return out
    }

    /** tiltX/tiltY in [-1, 1]. */
    fun draw(
        c: Canvas, w: Int, h: Int, bg: Bitmap?, fg: Bitmap?, cfg: ClockCfg,
        now: Date = Date(), tiltX: Float = 0f, tiltY: Float = 0f
    ) {
        c.drawColor(Color.BLACK)
        val mx = if (cfg.tilt) (w * MARGIN).roundToInt() else 0
        val my = if (cfg.tilt) (h * MARGIN).roundToInt() else 0
        val tx = if (cfg.tilt) tiltX else 0f
        val ty = if (cfg.tilt) tiltY else 0f

        val ix = -tx * cfg.tiltImage * mx - mx
        val iy = -ty * cfg.tiltImage * my - my
        val cdx = tx * cfg.tiltClock * w * 0.06f
        val cdy = ty * cfg.tiltClock * w * 0.06f

        val gKey = ImageGrade.key(cfg)
        val gf = ImageGrade.filter(cfg)
        val bgF = bg?.let { bgFitted(it, w + 2 * mx, h + 2 * my, gKey, gf) }
        if (bgF != null) c.drawBitmap(bgF, ix, iy, null)
        val fgF = fg?.let { fgFitted(it, w + 2 * mx, h + 2 * my, gKey, gf) }
        if (fgF != null && !cfg.depthEnabled) c.drawBitmap(fgF, ix, iy, null)
        drawClock(c, w, h, bgF, fgF, bg, cfg, now, cdx, cdy, mx, my)
        if (fgF != null && cfg.depthEnabled) c.drawBitmap(fgF, ix, iy, null)
    }

    private fun blurred(bgF: Bitmap, bgSrc: Bitmap, w: Int, h: Int, cfg: ClockCfg, mx: Int, my: Int): Bitmap {
        val sw = max(1, w / S)
        val sh = max(1, h / S)
        val r = max(0, (cfg.blur * 0.015f * h / S).roundToInt())
        val key = "${System.identityHashCode(bgSrc)}:$w:$h:$r:$mx:$bgFitKey"
        val cached = blurSmall
        if (cached != null && key == blurKey) return cached
        val crop = if (mx > 0 || my > 0) Bitmap.createBitmap(bgF, mx, my, w, h) else bgF
        val small = Bitmap.createScaledBitmap(crop, sw, sh, true)
        if (crop !== bgF && crop !== small) crop.recycle()
        val out = if (r >= 1) BlurUtil.boxBlur(small, r) else small
        blurSmall = out
        blurKey = key
        return out
    }

    private fun drawClock(
        c: Canvas, w: Int, h: Int, bgF: Bitmap?, fgF: Bitmap?, bgSrc: Bitmap?, cfg: ClockCfg, now: Date,
        dx: Float, dy: Float, mx: Int, my: Int
    ) {
        val minute = now.time / 60000L
        val stale = layout == null || clockCfg != cfg || clockMinute != minute ||
            clockW != w || clockH != h || clockBg != bgFitKey
        if (stale) {
            val lay = ClockLayoutEngine.build(ctx, w, h, cfg, now, textPaint, datePaint)
            layout = lay
            adaptive = if (cfg.autoColor) AdaptiveColor.analyze(bgF, fgF, lay.bounds, cfg, mx, my)
                else AdaptiveColor.Result(cfg.color, cfg.tint)
            glassDrawn = cfg.glass && bgF != null && bgSrc != null
            if (glassDrawn) {
                glass.render(w, h, lay, if (cfg.autoColor) cfg.copy(tint = adaptive.tint) else cfg,
                    textPaint, blurred(bgF!!, bgSrc!!, w, h, cfg, mx, my))
            }
            clockCfg = cfg
            clockMinute = minute
            clockW = w
            clockH = h
            clockBg = bgFitKey
        }
        val lay = layout ?: return

        c.save()
        c.translate(dx, dy)
        if (glassDrawn) {
            glass.blit(c)
        } else {
            textPaint.color = adaptive.text
            for (l in lay.lines) c.drawText(l.text, l.x, l.baseline, textPaint)
        }
        val date = lay.date
        if (date != null) {
            datePaint.color = if (glassDrawn) Color.argb(235, 255, 255, 255) else adaptive.text
            for (line in date) c.drawText(line.text, line.x, line.baseline, datePaint)
        }
        c.restore()
    }
}
