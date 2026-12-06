package com.example.depthclock.render

import android.graphics.*
import com.example.depthclock.data.ClockCfg
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/**
 * Tier-1 glass (Canvas only, sab phones par chalta hai).
 * Digits ka mask banakar uske andar: blurred background (frost) + tint + veil + grain + sheen,
 * phir edge rims, aur halka shadow bahar. Sab offscreen software bitmaps mein hota hai.
 * AGSL (Android 13+) refraction tier baad ke phase mein.
 */
class GlassRenderer {
    private var layer: Bitmap? = null
    private var tmp: Bitmap? = null
    private var mask: Bitmap? = null
    private var erode: Bitmap? = null
    private var outLayer: Bitmap? = null
    private var outRect: Rect? = null
    private var noiseShader: BitmapShader? = null
    private var noiseBitmap: Bitmap? = null

    private val dstIn = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val dstOut = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val plain = Paint(Paint.FILTER_BITMAP_FLAG)
    private val fillPaint = Paint()
    private val liftPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    private fun ensure(b: Bitmap?, w: Int, h: Int): Bitmap {
        if (b != null && b.width == w && b.height == h) return b
        b?.recycle()
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    }

    private fun noise(): BitmapShader {
        noiseShader?.let { return it }
        val n = 128
        val px = IntArray(n * n)
        val rnd = java.util.Random(7)
        for (i in px.indices) px[i] = Color.argb(rnd.nextInt(256), 255, 255, 255)
        val b = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
        noiseBitmap = b
        val s = BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        noiseShader = s
        return s
    }

    private fun drawLines(c: Canvas, layout: ClockLayout, p: Paint, dx: Float, dy: Float) {
        for (l in layout.lines) c.drawText(l.text, l.x + dx, l.baseline + dy, p)
    }

    private fun a(v: Float) = (v * 255f).toInt().coerceIn(0, 255)

    /** blur = chhota (1/4 res) already-blurred background, screen ke center-crop ke saath align. */
    /** Cached layer par blit karo (tilt ke dauraan har frame sasta). */
    fun blit(c: Canvas) {
        val l = outLayer ?: return
        val r = outRect ?: return
        c.drawBitmap(l, r.left.toFloat(), r.top.toFloat(), null)
    }

    fun release() {
        layer?.let { if (!it.isRecycled) it.recycle() }
        tmp?.let { if (!it.isRecycled) it.recycle() }
        mask?.let { if (!it.isRecycled) it.recycle() }
        erode?.let { if (!it.isRecycled) it.recycle() }
        noiseBitmap?.let { if (!it.isRecycled) it.recycle() }
        layer = null
        tmp = null
        mask = null
        erode = null
        outLayer = null
        outRect = null
        noiseBitmap = null
        noiseShader = null
    }

    /** Glass layer banata hai (heavy). Sirf tab call karo jab clock/settings/minute badle. */
    fun render(w: Int, h: Int, layout: ClockLayout, cfg: ClockCfg, textPaint: Paint, blur: Bitmap) {
        outRect = null
        val size = layout.textSize
        val pad = ceil(size * 0.06f).toInt() + 6
        val rect = Rect(
            floor(layout.bounds.left).toInt() - pad,
            floor(layout.bounds.top).toInt() - pad,
            ceil(layout.bounds.right).toInt() + pad,
            ceil(layout.bounds.bottom).toInt() + pad
        )
        if (!rect.intersect(0, 0, w, h)) return
        val rw = rect.width()
        val rh = rect.height()
        if (rw < 2 || rh < 2) return

        val l = ensure(layer, rw, rh); layer = l
        val t = ensure(tmp, rw, rh); tmp = t
        val m = ensure(mask, rw, rh); mask = m
        val lc = Canvas(l)
        val tc = Canvas(t)
        val mc = Canvas(m)
        val dx = -rect.left.toFloat()
        val dy = -rect.top.toFloat()
        val rwF = rw.toFloat()
        val rhF = rh.toFloat()

        l.eraseColor(0)

        // 1) mask: digits white
        m.eraseColor(0)
        textPaint.style = Paint.Style.FILL
        textPaint.color = Color.WHITE
        textPaint.shader = null
        textPaint.maskFilter = null
        drawLines(mc, layout, textPaint, dx, dy)

        // 2) soft shadow (sirf digits ke bahar)
        if (cfg.shadow > 0.01f) {
            val r = max(2f, size * 0.03f)
            textPaint.color = Color.argb(a(cfg.shadow * 0.45f), 0, 0, 0)
            textPaint.maskFilter = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL)
            drawLines(lc, layout, textPaint, dx, dy + r * 0.7f)
            textPaint.maskFilter = null
            lc.drawBitmap(m, 0f, 0f, dstOut)
        }

        // 3) glass fill: blurred backdrop (halka magnify = refraction) + tint + frost + sheen
        t.eraseColor(0)
        val fx = blur.width / w.toFloat()
        val fy = blur.height / h.toFloat()
        val k = 1f + cfg.refraction * 0.06f
        val cx = rect.exactCenterX() * fx
        val cy = rect.exactCenterY() * fy
        val hw = rw * fx / 2f / k
        val hh = rh * fy / 2f / k
        val src = Rect(
            floor(cx - hw).toInt().coerceAtLeast(0),
            floor(cy - hh).toInt().coerceAtLeast(0),
            ceil(cx + hw).toInt().coerceAtMost(blur.width),
            ceil(cy + hh).toInt().coerceAtMost(blur.height)
        )
        liftPaint.colorFilter = if (cfg.lift > 0.01f) {
            val sc = 1f + cfg.lift * 0.6f
            val off = cfg.lift * 58f
            ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                sc, 0f, 0f, 0f, off,
                0f, sc, 0f, 0f, off,
                0f, 0f, sc, 0f, off,
                0f, 0f, 0f, 1f, 0f
            )))
        } else null
        tc.drawBitmap(blur, src, Rect(0, 0, rw, rh), liftPaint)
        tc.drawColor(Color.argb(a(cfg.tintStrength), Color.red(cfg.tint), Color.green(cfg.tint), Color.blue(cfg.tint)))
        tc.drawColor(Color.argb(a(cfg.frost * 0.38f), 255, 255, 255))

        fillPaint.reset()
        fillPaint.shader = noise()
        fillPaint.alpha = a(cfg.frost * 0.30f)
        tc.drawRect(0f, 0f, rwF, rhF, fillPaint)

        if (cfg.reflection > 0.01f) {
            fillPaint.reset()
            fillPaint.shader = LinearGradient(
                0f, 0f, rwF, rhF,
                intArrayOf(
                    Color.argb(a(cfg.reflection * 0.40f), 255, 255, 255),
                    Color.argb(0, 255, 255, 255),
                    Color.argb(a(cfg.reflection * 0.12f), 255, 255, 255)
                ),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
            tc.drawRect(0f, 0f, rwF, rhF, fillPaint)
        }
        fillPaint.reset()

        tc.drawBitmap(m, 0f, 0f, dstIn)             // sirf digits ke andar
        plain.alpha = a(cfg.opacity)
        lc.drawBitmap(t, 0f, 0f, plain)             // transparency
        plain.alpha = 255

        // 4) edge highlights
        if (cfg.edge > 0.01f) {
            val d = max(1.5f, size * 0.011f)

            // top-left bright rim
            t.eraseColor(0)
            tc.drawBitmap(m, 0f, 0f, null)
            tc.drawBitmap(m, d, d, dstOut)
            tc.drawColor(Color.argb(a(cfg.edge * 0.95f), 255, 255, 255), PorterDuff.Mode.SRC_IN)
            lc.drawBitmap(t, 0f, 0f, null)

            // bottom-right soft rim
            t.eraseColor(0)
            tc.drawBitmap(m, 0f, 0f, null)
            tc.drawBitmap(m, -d * 0.8f, -d * 0.8f, dstOut)
            tc.drawColor(Color.argb(a(cfg.edge * 0.40f), 255, 255, 255), PorterDuff.Mode.SRC_IN)
            lc.drawBitmap(t, 0f, 0f, null)

            // hairline: mask minus eroded mask (stroke nahi, isliye glyph contours ke overlap se lines nahi aayengi)
            val e = max(1f, d * 0.55f)
            val er = ensure(erode, rw, rh); erode = er
            val ec = Canvas(er)
            er.eraseColor(0)
            ec.drawBitmap(m, 0f, 0f, null)
            ec.drawBitmap(m, e, 0f, dstIn)
            ec.drawBitmap(m, -e, 0f, dstIn)
            ec.drawBitmap(m, 0f, e, dstIn)
            ec.drawBitmap(m, 0f, -e, dstIn)
            t.eraseColor(0)
            tc.drawBitmap(m, 0f, 0f, null)
            tc.drawBitmap(er, 0f, 0f, dstOut)
            tc.drawColor(Color.argb(a(cfg.edge * 0.55f), 255, 255, 255), PorterDuff.Mode.SRC_IN)
            lc.drawBitmap(t, 0f, 0f, null)
        }

        outLayer = l
        outRect = rect
    }
}
