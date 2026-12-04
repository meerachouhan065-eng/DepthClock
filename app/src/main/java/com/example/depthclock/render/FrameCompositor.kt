package com.example.depthclock.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import com.example.depthclock.data.ClockCfg
import com.example.depthclock.grade.ImageGrade
import java.util.Date
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Side wallpaper sets transition through flowing vertical glass columns; clock stays anchored.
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

    private var clockCfg: ClockCfg? = null
    private var clockMinute = -1L
    private var clockW = 0
    private var clockH = 0
    private var clockBg = ""
    private var layout: ClockLayout? = null
    private var glassDrawn = false
    private var adaptive = AdaptiveColor.Result(Color.WHITE, Color.WHITE)
    private val sideFits = object : LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
            val remove = size > 5
            if (remove) eldest?.value?.let { if (!it.isRecycled) it.recycle() }
            return remove
        }
    }
    private var sideFitWidth = 0
    private var sideFitHeight = 0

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
        now: Date = Date(), tiltX: Float = 0f, tiltY: Float = 0f,
        leftImages: List<Bitmap> = emptyList(), rightImages: List<Bitmap> = emptyList()
    ) {
        c.drawColor(Color.BLACK)
        val gKey = ImageGrade.key(cfg)
        val gf = ImageGrade.filter(cfg)
        val bgF = bg?.let { bgFitted(it, w, h, gKey, gf) }
        if (bgF != null) c.drawBitmap(bgF, 0f, 0f, imgPaint)
        if (cfg.tilt && bgF != null) {
            val images = if (tiltX < 0f) leftImages else rightImages
            drawColumnTransition(c, w, h, bgF, images, kotlin.math.abs(tiltX).coerceIn(0f, 1f), if (tiltX < 0f) -1f else 1f, gKey, gf)
        }
        val fgF = fg?.let { fgFitted(it, w, h, gKey, gf) }
        if (fgF != null && !cfg.depthEnabled) c.drawBitmap(fgF, 0f, 0f, imgPaint)
        drawClock(c, w, h, bgF, fgF, bg, cfg, now, 0f, 0f, 0, 0)
        if (fgF != null && cfg.depthEnabled) c.drawBitmap(fgF, 0f, 0f, imgPaint)
    }

    private fun drawColumnTransition(c: Canvas, w: Int, h: Int, base: Bitmap, sequence: List<Bitmap>, amount: Float, direction: Float, gradeKey: String, filter: ColorFilter?) {
        if (sequence.isEmpty() || amount <= 0.001f) return
        if (sideFitWidth != w || sideFitHeight != h) {
            sideFits.values.forEach { if (!it.isRecycled) it.recycle() }
            sideFits.clear(); sideFitWidth = w; sideFitHeight = h
        }
        val frames = listOf(base) + sequence
        fun fitted(index: Int): Bitmap {
            if (index == 0) return base
            val image = frames[index]
            val key = "${System.identityHashCode(image)}:$w:$h:$gradeKey"
            return sideFits[key] ?: fitBitmap(image, w, h, filter).also { sideFits[key] = it }
        }
        val columns = 48
        val colW = w.toFloat() / columns
        val envelope = kotlin.math.sin(Math.PI * amount).toFloat()
        val finalStage = (frames.size - 1).toFloat()
        for (i in 0 until columns) {
            val phase = kotlin.math.sin((i.toFloat() / columns * 2f * Math.PI + amount * 2.4f) * direction).toFloat()
            val local = (amount * finalStage + phase * 0.42f * envelope).coerceIn(0f, finalStage)
            val from = local.toInt().coerceIn(0, frames.lastIndex)
            val to = (from + 1).coerceAtMost(frames.lastIndex)
            val blend = if (to == from) 0f else local - from
            val wave = colW * 0.22f * envelope
            val x0 = i * colW
            val x1 = (i + 1) * colW + 1f
            val path = Path().apply {
                moveTo(x0 + phase * wave, 0f)
                for (step in 0..12) {
                    val y = h * step / 12f
                    val bend = kotlin.math.sin(step / 12f * Math.PI * 2.0 + i * 0.55).toFloat() * wave
                    lineTo(x0 + phase * wave + bend, y)
                }
                for (step in 12 downTo 0) {
                    val y = h * step / 12f
                    val bend = kotlin.math.sin(step / 12f * Math.PI * 2.0 + (i + 1) * 0.55).toFloat() * wave
                    lineTo(x1 + phase * wave + bend, y)
                }
                close()
            }
            c.save(); c.clipPath(path)
            imgPaint.alpha = 255
            val shear = phase * wave * direction
            c.drawBitmap(fitted(from), shear, 0f, imgPaint)
            if (blend > 0.001f) {
                imgPaint.alpha = (blend * 255).toInt()
                c.drawBitmap(fitted(to), shear, 0f, imgPaint)
            }
            c.restore()
        }
        imgPaint.alpha = 255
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
