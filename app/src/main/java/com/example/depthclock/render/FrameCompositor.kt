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
import kotlin.math.pow
import kotlin.math.roundToInt

class FrameCompositor(private val ctx: Context) {
    private val S = 4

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
    private var bgBlurBmp: Bitmap? = null
    private var bgBlurKey = ""

    private var clockCfg: ClockCfg? = null
    private var clockMinute = -1L
    private var clockW = 0
    private var clockH = 0
    private var clockBg = ""
    private var layout: ClockLayout? = null
    private var glassDrawn = false
    private var adaptive = AdaptiveColor.Result(Color.WHITE, Color.WHITE)
    private var autoContrast = AdaptiveColor.Result(Color.WHITE, Color.WHITE)

    fun invalidateClock() { clockMinute = -1L }

    private fun fitBitmap(src: Bitmap, fw: Int, fh: Int, filter: ColorFilter?, cropBiasY: Float = 0.5f): Bitmap {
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
        m.postTranslate((fw - cur.width * cs) / 2f, (fh - cur.height * cs) * cropBiasY.coerceIn(0f, 1f))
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
        val biasY = if (bg.height / bg.width.toFloat() > fh / fw.toFloat()) 0.38f else 0.5f
        val out = fitBitmap(bg, fw, fh, gf, biasY)
        bgFit = out
        bgFitKey = key
        return out
    }

    private fun fgFitted(fg: Bitmap, fw: Int, fh: Int, gKey: String, gf: ColorFilter?): Bitmap {
        val key = "${System.identityHashCode(fg)}:${fg.width}x${fg.height}:$fw:$fh:$gKey"
        val c = fgFit
        if (c != null && key == fgFitKey) return c
        val biasY = if (fg.height / fg.width.toFloat() > fh / fw.toFloat()) 0.38f else 0.5f
        val out = fitBitmap(fg, fw, fh, gf, biasY)
        fgFit = out
        fgFitKey = key
        return out
    }

    private fun drawLayerWithParallax(
        c: Canvas, bmp: Bitmap, w: Int, h: Int,
        tiltX: Float, tiltY: Float, depthFactor: Float, alpha: Int = 255
    ) {
        val shiftX = tiltX * w * 0.020f * depthFactor
        val shiftY = tiltY * h * 0.014f * depthFactor
        val overscan = if (depthFactor != 0f) 1.05f else 1f
        imgPaint.alpha = alpha
        c.save()
        c.translate(shiftX, shiftY)
        if (overscan != 1f) c.scale(overscan, overscan, w * 0.5f, h * 0.5f)
        c.drawBitmap(bmp, 0f, 0f, imgPaint)
        c.restore()
        imgPaint.alpha = 255
    }

    fun drawBackgroundOnly(
        c: Canvas, w: Int, h: Int, bg: Bitmap?, cfg: ClockCfg,
        tiltX: Float = 0f, tiltY: Float = 0f, blurMix: Float = 1f
    ) {
        c.drawColor(Color.BLACK)
        if (bg == null) return
        val bgF = bgFitted(bg, w, h, ImageGrade.key(cfg), ImageGrade.filter(cfg))
        val factor = if (cfg.tilt && cfg.parallax) -1f else 0f
        drawLayerWithParallax(c, bgF, w, h, tiltX, tiltY, factor)
        drawBackgroundBlurOnly(c, w, h, bg, cfg, tiltX, tiltY,
            (blurMix.coerceIn(0f, 1f) * 255f).toInt())
    }

    fun drawBackgroundBlurOnly(
        c: Canvas, w: Int, h: Int, bg: Bitmap?, cfg: ClockCfg,
        tiltX: Float = 0f, tiltY: Float = 0f, alpha: Int = 255
    ) {
        val slider = cfg.bgBlur.coerceIn(0f, 1f)
        if (bg == null || slider <= 0f || alpha <= 0) return
        // Blend the minimum one-pixel blur in gradually. Without this curve,
        // the integer radius rounding makes the first few slider percent jump
        // straight to a visibly strong blur.
        val sliderMix = slider.toDouble().pow(1.6).toFloat()
        val effectiveAlpha = (alpha * sliderMix).roundToInt().coerceIn(0, 255)
        if (effectiveAlpha == 0) return
        val bgF = bgFitted(bg, w, h, ImageGrade.key(cfg), ImageGrade.filter(cfg))
        val factor = if (cfg.tilt && cfg.parallax) -1f else 0f
        drawLayerWithParallax(c, bgDisplay(bgF, w, h, cfg), w, h, tiltX, tiltY, factor, effectiveAlpha)
    }

    fun drawForegroundOnly(
        c: Canvas, w: Int, h: Int, fg: Bitmap?, cfg: ClockCfg,
        tiltX: Float = 0f, tiltY: Float = 0f, alpha: Int = 255
    ) {
        if (fg == null || alpha <= 0) return
        val fgF = fgFitted(fg, w, h, ImageGrade.key(cfg), ImageGrade.filter(cfg))
        val factor = if (cfg.tilt && cfg.parallax) 1.15f else 0f
        drawLayerWithParallax(c, fgF, w, h, tiltX, tiltY, factor, alpha)
    }

    fun drawClockLayer(
        c: Canvas, w: Int, h: Int, bg: Bitmap?, fg: Bitmap?, cfg: ClockCfg, now: Date
    ) {
        val gKey = ImageGrade.key(cfg)
        val gf = ImageGrade.filter(cfg)
        val bgF = bg?.let { bgFitted(it, w, h, gKey, gf) }
        val fgF = fg?.let { fgFitted(it, w, h, gKey, gf) }
        drawClock(c, w, h, bgF, fgF, bg, cfg, now, 0f, 0f, 0, 0)
    }

    fun draw(
        c: Canvas, w: Int, h: Int, bg: Bitmap?, fg: Bitmap?, cfg: ClockCfg,
        now: Date = Date(), tiltX: Float = 0f, tiltY: Float = 0f
    ) {
        c.drawColor(Color.BLACK)
        val gKey = ImageGrade.key(cfg)
        val gf = ImageGrade.filter(cfg)
        val bgF = bg?.let { bgFitted(it, w, h, gKey, gf) }
        val fgF = fg?.let { fgFitted(it, w, h, gKey, gf) }
        val parallax = cfg.tilt && cfg.parallax

        if (bgF != null) {
            drawLayerWithParallax(c, bgF, w, h, tiltX, tiltY, if (parallax) -1f else 0f)
            drawBackgroundBlurOnly(c, w, h, bg, cfg, tiltX, tiltY)
        }
        if (fgF != null && !cfg.depthEnabled) {
            drawLayerWithParallax(c, fgF, w, h, tiltX, tiltY, if (parallax) 1.15f else 0f)
        }
        val clockShiftX = if (parallax) tiltX * w * 0.003f else 0f
        val clockShiftY = if (parallax) tiltY * h * 0.002f else 0f
        drawClock(c, w, h, bgF, fgF, bg, cfg, now, clockShiftX, clockShiftY, 0, 0)
        if (fgF != null && cfg.depthEnabled) {
            drawLayerWithParallax(c, fgF, w, h, tiltX, tiltY, if (parallax) 1.15f else 0f)
        }
    }

    fun release() {
        glass.release()
        bgFit?.let { if (!it.isRecycled) it.recycle() }
        fgFit?.let { if (!it.isRecycled) it.recycle() }
        blurSmall?.let { if (!it.isRecycled) it.recycle() }
        bgBlurBmp?.let { if (!it.isRecycled) it.recycle() }
        bgFit = null; fgFit = null; blurSmall = null; bgBlurBmp = null
        bgFitKey = ""; fgFitKey = ""; blurKey = ""
        bgBlurKey = ""
        layout = null
    }

    private fun bgDisplay(bgF: Bitmap, w: Int, h: Int, cfg: ClockCfg): Bitmap {
        if (cfg.bgBlur <= 0.01f) {
            bgBlurBmp?.let { if (!it.isRecycled) it.recycle() }
            bgBlurBmp = null
            bgBlurKey = ""
            return bgF
        }
        val key = "$bgFitKey:${cfg.bgBlur}"
        bgBlurBmp?.let { if (!it.isRecycled && bgBlurKey == key) return it }

        val sw = max(1, w / S)
        val sh = max(1, h / S)
        val small = Bitmap.createScaledBitmap(bgF, sw, sh, true)
        val radius = max(1, (cfg.bgBlur * 0.024f * h / S).roundToInt())
        val blurredSmall = BlurUtil.boxBlur(small, radius)
        if (small !== bgF && !small.isRecycled) small.recycle()
        val scaled = Bitmap.createScaledBitmap(blurredSmall, w, h, true)
        if (scaled !== blurredSmall && !blurredSmall.isRecycled) blurredSmall.recycle()

        bgBlurBmp?.let { if (!it.isRecycled) it.recycle() }
        bgBlurBmp = scaled
        bgBlurKey = key
        return scaled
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
            autoContrast = if (cfg.autoColor || cfg.glass) {
                AdaptiveColor.analyze(bgF, fgF, lay.bounds, cfg, mx, my)
            } else AdaptiveColor.Result(cfg.color, cfg.tint)
            adaptive = if (cfg.autoColor) autoContrast else AdaptiveColor.Result(cfg.color, cfg.tint)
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
            val baseCol = if (cfg.autoColor || cfg.glass) autoContrast.text else cfg.color
            datePaint.color = Color.argb(235, Color.red(baseCol), Color.green(baseCol), Color.blue(baseCol))
            for (line in date) c.drawText(line.text, line.x, line.baseline, datePaint)
        }
        if (cfg.greeting.isNotBlank()) {
            val oldAlign = datePaint.textAlign
            val oldSize = datePaint.textSize
            val oldColor = datePaint.color
            datePaint.textAlign = Paint.Align.CENTER
            datePaint.textSize = h * 0.028f
            datePaint.color = if (cfg.autoColor || cfg.glass) autoContrast.text else cfg.color
            datePaint.setShadowLayer(h * 0.004f, 0f, h * 0.001f, Color.argb(110, 0, 0, 0))
            c.drawText(cfg.greeting.trim(), w * 0.5f, h * 0.87f, datePaint)
            datePaint.clearShadowLayer()
            datePaint.textAlign = oldAlign
            datePaint.textSize = oldSize
            datePaint.color = oldColor
        }
        c.restore()
    }
}
