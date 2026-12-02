package com.example.depthclock.render

import android.graphics.Bitmap
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * ML Kit ke confidence mask ko original image ke edges ke hisaab se refine karta hai (guided filter),
 * aur cutout ke RGB seedha original full-res image se leta hai. Isse hair/line-art ke kinaare
 * ML Kit ke default cutout se zyada saaf aate hain.
 */
object MaskRefiner {

    /** null return = refine nahi ho paya (size mismatch etc.), caller ML Kit ka foregroundBitmap use kare. */
    fun cutout(src: Bitmap, conf: FloatBuffer): Bitmap? {
        val w = src.width
        val h = src.height
        if (conf.capacity() != w * h) return null

        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)

        // refinement chhote resolution par (long edge <= 1280): fast aur memory-safe
        val long = max(w, h)
        val scale = if (long > 1280) 1280f / long else 1f
        val sw = max(1, (w * scale).roundToInt())
        val sh = max(1, (h * scale).roundToInt())

        val small = Bitmap.createScaledBitmap(src, sw, sh, true)
        val sp = IntArray(sw * sh)
        small.getPixels(sp, 0, sw, 0, 0, sw, sh)
        if (small !== src) small.recycle()

        val guide = FloatArray(sw * sh)
        val p = FloatArray(sw * sh)
        for (y in 0 until sh) {
            val fy = min(h - 1, (y / scale).toInt())
            for (x in 0 until sw) {
                val k = y * sw + x
                val c = sp[k]
                val r = (c shr 16) and 255
                val g = (c shr 8) and 255
                val b = c and 255
                guide[k] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                val fx = min(w - 1, (x / scale).toInt())
                p[k] = conf.get(fy * w + fx).coerceIn(0f, 1f)
            }
        }

        val q = guidedFilter(guide, p, sw, sh, 6, 1e-3f)
        for (k in q.indices) q[k] = smoothstep(0.30f, 0.70f, q[k])

        // full-res alpha (bilinear upsample) + original RGB
        val out = IntArray(w * h)
        val sx = if (sw > 1) (sw - 1).toFloat() / max(1, w - 1) else 0f
        val sy = if (sh > 1) (sh - 1).toFloat() / max(1, h - 1) else 0f
        for (y in 0 until h) {
            val gy = y * sy
            val y0 = gy.toInt().coerceIn(0, sh - 1)
            val y1 = min(sh - 1, y0 + 1)
            val ty = gy - y0
            for (x in 0 until w) {
                val gx = x * sx
                val x0 = gx.toInt().coerceIn(0, sw - 1)
                val x1 = min(sw - 1, x0 + 1)
                val tx = gx - x0
                val top = q[y0 * sw + x0] * (1 - tx) + q[y0 * sw + x1] * tx
                val bot = q[y1 * sw + x0] * (1 - tx) + q[y1 * sw + x1] * tx
                val a = ((top * (1 - ty) + bot * ty) * 255f + 0.5f).toInt().coerceIn(0, 255)
                out[y * w + x] = (a shl 24) or (px[y * w + x] and 0x00FFFFFF)
            }
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, w, 0, 0, w, h)
        return bmp
    }

    private fun smoothstep(lo: Float, hi: Float, v: Float): Float {
        val t = ((v - lo) / (hi - lo)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun guidedFilter(i: FloatArray, p: FloatArray, w: Int, h: Int, r: Int, eps: Float): FloatArray {
        val n = w * h
        val meanI = box(i, w, h, r)
        val meanP = box(p, w, h, r)
        val corrI = box(FloatArray(n) { i[it] * i[it] }, w, h, r)
        val corrIp = box(FloatArray(n) { i[it] * p[it] }, w, h, r)
        val a = FloatArray(n)
        val b = FloatArray(n)
        for (k in 0 until n) {
            val varI = corrI[k] - meanI[k] * meanI[k]
            val cov = corrIp[k] - meanI[k] * meanP[k]
            val ak = cov / (varI + eps)
            a[k] = ak
            b[k] = meanP[k] - ak * meanI[k]
        }
        val ma = box(a, w, h, r)
        val mb = box(b, w, h, r)
        return FloatArray(n) { ma[it] * i[it] + mb[it] }
    }

    /** Sliding-window mean filter (clamped borders). */
    private fun box(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val tmp = FloatArray(w * h)
        val out = FloatArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (x in 0..min(r, w - 1)) sum += src[row + x]
            for (x in 0 until w) {
                val lo = max(0, x - r)
                val hi = min(w - 1, x + r)
                tmp[row + x] = sum / (hi - lo + 1)
                val add = x + r + 1
                if (add < w) sum += src[row + add]
                val sub = x - r
                if (sub >= 0) sum -= src[row + sub]
            }
        }
        for (x in 0 until w) {
            var sum = 0f
            for (y in 0..min(r, h - 1)) sum += tmp[y * w + x]
            for (y in 0 until h) {
                val lo = max(0, y - r)
                val hi = min(h - 1, y + r)
                out[y * w + x] = sum / (hi - lo + 1)
                val add = y + r + 1
                if (add < h) sum += tmp[add * w + x]
                val sub = y - r
                if (sub >= 0) sum -= tmp[sub * w + x]
            }
        }
        return out
    }
}
