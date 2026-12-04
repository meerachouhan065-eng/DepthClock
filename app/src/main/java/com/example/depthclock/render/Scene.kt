package com.example.depthclock.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import com.example.depthclock.data.ClockCfg
import com.example.depthclock.data.Store
import java.util.Date
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class Scene(private val ctx: Context) {

    private inner class Ver(val bg: Bitmap?, val fg: Bitmap?, val owned: Boolean) {
        val comp = FrameCompositor(ctx)
        var bgBuf: Bitmap? = null
        var bgBufCfg: ClockCfg? = null

        fun release() {
            comp.release()
            bgBuf?.let { if (!it.isRecycled) it.recycle() }
            bgBuf = null
            if (owned) {
                bg?.let { if (!it.isRecycled) it.recycle() }
                fg?.let { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    var onReady: (() -> Unit)? = null

    private val handler = Handler(Looper.getMainLooper())
    private var base: Ver? = null
    private val sides = LinkedHashMap<String, Ver>(4, 0.75f, true)
    private val loading = HashSet<String>()
    private val failed = HashSet<String>()
    private var gen = 0

    private val fluteAngle = 14f
    private val stripPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val linePaint = Paint().apply { color = Color.WHITE; strokeWidth = 1.5f }
    private val flutePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var fluteShader: LinearGradient? = null
    private var fluteColW = 0f
    private val fluteMat = Matrix()
    private var shaderA: BitmapShader? = null
    private var shaderB: BitmapShader? = null
    private var lastA: Bitmap? = null
    private var lastB: Bitmap? = null
    private val shaderMat = Matrix()
    private val dstR = RectF()
    private val wakePaint = Paint()

    fun invalidateClock() {
        base?.comp?.invalidateClock()
        sides.values.forEach { it.comp.invalidateClock() }
    }

    fun clearSides() {
        gen++
        sides.values.forEach { it.release() }
        sides.clear()
        loading.clear()
        failed.clear()
        shaderA = null
        shaderB = null
        lastA = null
        lastB = null
    }

    private fun baseFor(bg: Bitmap?, fg: Bitmap?): Ver {
        val b = base
        if (b != null && b.bg === bg && b.fg === fg) return b
        b?.release()
        val n = Ver(bg, fg, false)
        base = n
        return n
    }

    private fun sideVer(side: String, index: Int): Ver? {
        val key = "$side:$index"
        sides[key]?.let { return it }
        if (key in failed || key in loading) return null
        loading.add(key)
        val myGen = gen
        thread {
            val pair = try { Store.loadSideVersion(ctx, side, index) } catch (e: Throwable) { null }
            handler.post {
                if (myGen != gen) {
                    pair?.first?.recycle(); pair?.second?.recycle()
                } else {
                    loading.remove(key)
                    if (pair == null) {
                        failed.add(key)
                    } else {
                        sides[key] = Ver(pair.first, pair.second, true)
                        while (sides.size > 2) {
                            val eldest = sides.entries.iterator().next()
                            eldest.value.release()
                            sides.remove(eldest.key)
                        }
                        onReady?.invoke()
                    }
                }
            }
        }
        return null
    }

    private fun bgBufferOf(v: Ver, w: Int, h: Int, cfg: ClockCfg): Bitmap {
        var f = v.bgBuf
        if (f == null || f.width != w || f.height != h) {
            f?.recycle()
            f = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            v.bgBuf = f
            v.bgBufCfg = null
        }
        if (v.bgBufCfg != cfg) {
            v.comp.drawBackgroundOnly(Canvas(f), w, h, v.bg, cfg)
            v.bgBufCfg = cfg
        }
        return f
    }

    fun draw(
        c: Canvas, w: Int, h: Int, bg: Bitmap?, fg: Bitmap?, cfg: ClockCfg,
        now: Date, tiltX: Float, tiltY: Float = 0f, wakeProgress: Float = 1f
    ) {
        val progress = wakeProgress.coerceIn(0f, 1f)
        if (progress >= 1f) {
            drawContent(c, w, h, bg, fg, cfg, now, tiltX, tiltY)
            return
        }
        val ease = 1f - (1f - progress) * (1f - progress) * (1f - progress)
        c.save()
        val scale = 1.07f - 0.07f * ease
        c.scale(scale, scale, w * 0.5f, h * 0.5f)
        drawContent(c, w, h, bg, fg, cfg, now, tiltX, tiltY)
        wakePaint.color = Color.argb(((1f - ease) * 180f).toInt().coerceIn(0, 180), 0, 0, 0)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), wakePaint)
        c.restore()
    }

    private fun drawContent(c: Canvas, w: Int, h: Int, bg: Bitmap?, fg: Bitmap?, cfg: ClockCfg, now: Date, tiltX: Float, tiltY: Float) {
        val b = baseFor(bg, fg)
        val side = if (tiltX < 0f) "left" else "right"
        val n = Store.sideCount(ctx, side)
        val amount = abs(tiltX).coerceIn(0f, 1f)
        if (!cfg.tilt || bg == null || n == 0) {
            b.comp.draw(c, w, h, b.bg, b.fg, cfg, now, tiltX, tiltY)
            return
        }
        if (amount <= 0.003f) {
            drawSequenceEndpoint(c, w, h, b, b, cfg, now, tiltX, tiltY)
            return
        }

        val pos = amount * n
        val from = floor(pos).toInt().coerceIn(0, n)
        val to = min(from + 1, n)
        val t = pos - from

        val vFrom = if (from == 0) b else sideVer(side, from - 1)
        val vTo = if (to == 0) b else sideVer(side, to - 1)

        if (from == to || t <= 0.003f) {
            val v = vFrom ?: b
            drawSequenceEndpoint(c, w, h, v, b, cfg, now, tiltX, tiltY)
            return
        }
        if (vFrom == null || vTo == null) {
            val v = vFrom ?: b
            drawSequenceEndpoint(c, w, h, v, b, cfg, now, tiltX, tiltY)
            return
        }

        val bgA = bgBufferOf(vFrom, w, h, cfg)
        val bgB = bgBufferOf(vTo, w, h, cfg)
        drawFlutedStrips(c, w, h, bgA, bgB, t, if (tiltX < 0f) -1f else 1f)

        if (!cfg.depthEnabled) {
            drawCutoutFluted(c, w, h, vFrom, vTo, cfg, t, tiltX, tiltY, if (tiltX < 0f) -1f else 1f)
        }

        b.comp.drawClockLayer(c, w, h, b.bg, b.fg, cfg, now)

        if (cfg.depthEnabled) {
            drawCutoutFluted(c, w, h, vFrom, vTo, cfg, t, tiltX, tiltY, if (tiltX < 0f) -1f else 1f)
        }
    }

    private fun drawSequenceEndpoint(
        c: Canvas, w: Int, h: Int, v: Ver, baseVer: Ver, cfg: ClockCfg,
        now: Date, tiltX: Float, tiltY: Float
    ) {
        // Match transition backgrounds (which are rendered without parallax) at
        // the endpoints; keep foreground movement and the clock independent.
        v.comp.drawBackgroundOnly(c, w, h, v.bg, cfg, 0f, 0f)
        if (!cfg.depthEnabled) {
            v.comp.drawForegroundOnly(c, w, h, v.fg, cfg, tiltX, tiltY)
        }
        baseVer.comp.drawClockLayer(c, w, h, baseVer.bg, baseVer.fg, cfg, now)
        if (cfg.depthEnabled) {
            v.comp.drawForegroundOnly(c, w, h, v.fg, cfg, tiltX, tiltY)
        }
    }

    private fun drawCutoutFluted(
        c: Canvas, w: Int, h: Int, vFrom: Ver, vTo: Ver, cfg: ClockCfg,
        t: Float, tiltX: Float, tiltY: Float, dir: Float
    ) {
        val angle = fluteAngle * dir
        val cx = w * 0.5f
        val cy = h * 0.5f
        val diag = hypot(w.toFloat(), h.toFloat())
        val cols = 14
        val colW = diag / cols
        val left0 = cx - diag * 0.5f
        val top0 = cy - diag * 0.5f
        val bot0 = cy + diag * 0.5f
        c.save()
        c.rotate(angle, cx, cy)
        for (i in 0 until cols) {
            val x0 = left0 + i * colW
            val x1 = x0 + colW
            val p = fluteColumnProgress(i, cols, t, dir)
            c.save()
            c.clipRect(x0, top0, x1, bot0)
            c.rotate(-angle, cx, cy)
            if (p < 0.999f) {
                val alphaA = ((1f - p) * 255f).toInt().coerceIn(0, 255)
                vFrom.comp.drawForegroundOnly(c, w, h, vFrom.fg, cfg, tiltX, tiltY, alphaA)
            }
            if (p > 0.001f) {
                val alphaB = (p * 255f).toInt().coerceIn(0, 255)
                vTo.comp.drawForegroundOnly(c, w, h, vTo.fg, cfg, tiltX, tiltY, alphaB)
            }
            c.restore()
        }
        c.restore()
    }

    private fun fluteColumnProgress(i: Int, cols: Int, t: Float, dir: Float): Float {
        val spread = 0.45f
        val noise = hash01(i)
        val sweep = if (dir > 0f) i / (cols - 1f) else 1f - i / (cols - 1f)
        val delay = spread * (0.15f * noise + 0.85f * sweep)
        return ((t - delay) / (1f - spread)).coerceIn(0f, 1f)
    }

    private fun hash01(i: Int): Float {
        var x = i * 374761393 + 668265263
        x = (x xor (x ushr 13)) * 1274126177
        x = x xor (x ushr 16)
        return ((x and 0x7fffffff) % 1000) / 1000f
    }

    private fun drawFlutedStrips(c: Canvas, w: Int, h: Int, a: Bitmap, b: Bitmap, t: Float, dir: Float) {
        val angle = fluteAngle * dir
        val cx = w * 0.5f
        val cy = h * 0.5f
        val diag = hypot(w.toFloat(), h.toFloat())
        val cols = 14
        val colW = diag / cols
        val left0 = cx - diag * 0.5f
        val top0 = cy - diag * 0.5f
        val bot0 = cy + diag * 0.5f
        if (lastA !== a) {
            shaderA = BitmapShader(a, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            lastA = a
        }
        if (lastB !== b) {
            shaderB = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            lastB = b
        }
        if (fluteShader == null || fluteColW != colW) {
            fluteShader = LinearGradient(
                0f, 0f, colW, 0f,
                intArrayOf(0x66FFFFFF, 0x22E4EEFF, 0x0CFFFFFF, 0x1E000818, 0x44FFFFFF),
                floatArrayOf(0f, 0.22f, 0.55f, 0.85f, 1f),
                Shader.TileMode.CLAMP
            )
            fluteColW = colW
        }

        val env = FloatArray(cols)
        c.save()
        c.rotate(angle, cx, cy)
        for (i in 0 until cols) {
            val noise = hash01(i)
            val x0 = left0 + i * colW
            val x1 = x0 + colW

            val p = fluteColumnProgress(i, cols, t, dir)
            val e = sin(Math.PI * p).toFloat()
            env[i] = e

            val off = e * colW * 1.15f * dir * (0.7f + 0.6f * noise)
            dstR.set(x0, top0, x1, bot0)

            if (p < 0.999f) {
                shaderMat.setRotate(-angle, cx, cy)
                shaderMat.preTranslate(-off, 0f)
                shaderA!!.setLocalMatrix(shaderMat)
                stripPaint.shader = shaderA
                stripPaint.alpha = 255
                c.drawRect(dstR, stripPaint)
            }
            if (p > 0.001f) {
                shaderMat.setRotate(-angle, cx, cy)
                shaderMat.preTranslate(-off, 0f)
                shaderB!!.setLocalMatrix(shaderMat)
                stripPaint.shader = shaderB
                stripPaint.alpha = (p * 255).toInt().coerceIn(0, 255)
                c.drawRect(dstR, stripPaint)
            }
            if (e > 0.01f) {
                fluteMat.setTranslate(x0, top0)
                fluteShader!!.setLocalMatrix(fluteMat)
                flutePaint.shader = fluteShader
                flutePaint.alpha = (e * 225f).toInt().coerceIn(0, 225)
                c.drawRect(dstR, flutePaint)
            }
        }
        stripPaint.shader = null
        stripPaint.alpha = 255
        flutePaint.alpha = 255

        for (i in 1 until cols) {
            val e = env[i]
            if (e > 0.02f) {
                linePaint.alpha = (e * 95f).toInt().coerceIn(0, 95)
                val x = left0 + i * colW
                c.drawLine(x, top0, x, bot0, linePaint)
            }
        }
        linePaint.alpha = 255
        c.restore()
    }
}
