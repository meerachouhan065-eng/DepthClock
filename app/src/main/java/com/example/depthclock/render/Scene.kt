package com.example.depthclock.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import com.example.depthclock.data.ClockCfg
import com.example.depthclock.data.Store
import java.util.Date
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * Wallpaper versions (center = main image, + left/right sequences). Har version ek poora frame hai:
 * apna background + apna clock + apna subject cutout. Tilt par do adjacent frames ke beech
 * "fluted glass" vertical strips mein transition hota hai (har strip alag waqt par, thoda khisakti/stretch hoti hui).
 * Memory ke liye side versions lazily background thread mein load hoti hain (max 2 cached).
 */
class Scene(private val ctx: Context) {

    private inner class Ver(val bg: Bitmap?, val fg: Bitmap?, val owned: Boolean) {
        val comp = FrameCompositor(ctx)
        var frame: Bitmap? = null
        var frameCfg: ClockCfg? = null
        var frameMinute = -1L

        fun release() {
            comp.release()
            frame?.let { if (!it.isRecycled) it.recycle() }
            frame = null
            if (owned) {
                bg?.let { if (!it.isRecycled) it.recycle() }
                fg?.let { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    /** Side version load hone par redraw maangne ke liye. */
    var onReady: (() -> Unit)? = null

    private val handler = Handler(Looper.getMainLooper())
    private var base: Ver? = null
    private val sides = LinkedHashMap<String, Ver>(4, 0.75f, true)
    private val loading = HashSet<String>()
    private val failed = HashSet<String>()
    private var gen = 0

    private val stripPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val linePaint = Paint().apply { color = Color.WHITE; strokeWidth = 1.5f }
    private val srcR = Rect()
    private val dstR = RectF()

    fun invalidateClock() {
        base?.let { it.comp.invalidateClock(); it.frameMinute = -1L }
        sides.values.forEach { it.comp.invalidateClock(); it.frameMinute = -1L }
    }

    /** Side images/sequences badle to cache khali karo. */
    fun clearSides() {
        gen++
        sides.values.forEach { it.release() }
        sides.clear()
        loading.clear()
        failed.clear()
    }

    private fun baseFor(bg: Bitmap?, fg: Bitmap?): Ver {
        val b = base
        if (b != null && b.bg === bg && b.fg === fg) return b
        b?.release()
        val n = Ver(bg, fg, false)
        base = n
        return n
    }

    /** Cached side version, ya null (aur background load shuru). */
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

    private fun frameOf(v: Ver, w: Int, h: Int, cfg: ClockCfg, now: Date): Bitmap {
        var f = v.frame
        if (f == null || f.width != w || f.height != h) {
            f?.recycle()
            f = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            v.frame = f
            v.frameCfg = null
        }
        val minute = now.time / 60000L
        if (v.frameCfg != cfg || v.frameMinute != minute) {
            v.comp.draw(Canvas(f), w, h, v.bg, v.fg, cfg, now)
            v.frameCfg = cfg
            v.frameMinute = minute
        }
        return f
    }

    /** tiltX in [-1, 1]: negative = left sequence, positive = right sequence. */
    fun draw(c: Canvas, w: Int, h: Int, bg: Bitmap?, fg: Bitmap?, cfg: ClockCfg, now: Date, tiltX: Float) {
        val b = baseFor(bg, fg)
        val side = if (tiltX < 0f) "left" else "right"
        val n = Store.sideCount(ctx, side)
        val amount = abs(tiltX).coerceIn(0f, 1f)
        if (!cfg.tilt || bg == null || n == 0 || amount <= 0.003f) {
            b.comp.draw(c, w, h, b.bg, b.fg, cfg, now)
            return
        }

        val pos = amount * n
        val from = floor(pos).toInt().coerceIn(0, n)
        val to = min(from + 1, n)
        val t = pos - from

        val vFrom = if (from == 0) b else sideVer(side, from - 1)
        val vTo = if (to == 0) b else sideVer(side, to - 1)

        if (from == to || t <= 0.003f) {
            (vFrom ?: b).comp.draw(c, w, h, (vFrom ?: b).bg, (vFrom ?: b).fg, cfg, now)
            return
        }
        if (vFrom == null || vTo == null) {
            // load ho rahi hai: tab tak jo available hai wahi dikhao
            val v = vFrom ?: b
            v.comp.draw(c, w, h, v.bg, v.fg, cfg, now)
            return
        }
        val fa = frameOf(vFrom, w, h, cfg, now)
        val fb = frameOf(vTo, w, h, cfg, now)
        drawStrips(c, w, h, fa, fb, t, if (tiltX < 0f) -1f else 1f)
    }

    private fun hash01(i: Int): Float {
        var x = i * 374761393 + 668265263
        x = (x xor (x ushr 13)) * 1274126177
        x = x xor (x ushr 16)
        return ((x and 0x7fffffff) % 1000) / 1000f
    }

    /** Fluted glass: har column apni progress par A se B mein, beech mein thodi shifted/stretched. */
    private fun drawStrips(c: Canvas, w: Int, h: Int, a: Bitmap, b: Bitmap, t: Float, dir: Float) {
        val cols = 24
        val colW = w / cols.toFloat()
        val spread = 0.35f
        val env = FloatArray(cols)
        for (i in 0 until cols) {
            val noise = hash01(i)
            val sweep = if (dir > 0f) i / (cols - 1f) else 1f - i / (cols - 1f)
            val delay = spread * (0.6f * noise + 0.4f * sweep)
            val p = ((t - delay) / (1f - spread)).coerceIn(0f, 1f)
            val e = sin(Math.PI * p).toFloat()
            env[i] = e
            val x0 = i * colW
            val x1 = if (i == cols - 1) w.toFloat() else x0 + colW
            val off = e * colW * 0.9f * dir * (0.6f + 0.8f * noise)
            val mag = e * colW * 0.6f
            val sl = (x0 + off - mag / 2f).coerceIn(0f, w - 2f)
            val sr = (x1 + off + mag / 2f).coerceIn(sl + 1f, w.toFloat())
            srcR.set(sl.toInt(), 0, sr.toInt().coerceAtLeast(sl.toInt() + 1), h)
            dstR.set(x0, 0f, x1, h.toFloat())
            if (p < 0.999f) {
                stripPaint.alpha = 255
                c.drawBitmap(a, srcR, dstR, stripPaint)
            }
            if (p > 0.001f) {
                stripPaint.alpha = (p * 255).toInt().coerceIn(0, 255)
                c.drawBitmap(b, srcR, dstR, stripPaint)
            }
        }
        stripPaint.alpha = 255
        // glass edges: strips ke beech patli halki lines (sirf transition ke dauraan)
        for (i in 1 until cols) {
            val e = env[i]
            if (e > 0.02f) {
                linePaint.alpha = (e * 70f).toInt().coerceIn(0, 255)
                val x = i * colW
                c.drawLine(x, 0f, x, h.toFloat(), linePaint)
            }
        }
    }
}
