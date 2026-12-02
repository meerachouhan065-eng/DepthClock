package com.example.depthclock.render

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

/** Chhote bitmap ke liye CPU box blur (3 pass ~ gaussian). Sirf 1/4-res bitmap par chalate hain. */
object BlurUtil {
    fun boxBlur(src: Bitmap, radius: Int): Bitmap {
        val w = src.width
        val h = src.height
        val r = radius.coerceIn(1, max(1, min(w, h) / 2 - 1))
        val a = IntArray(w * h)
        val b = IntArray(w * h)
        src.getPixels(a, 0, w, 0, 0, w, h)
        repeat(3) {
            pass(a, b, w, h, r, true)
            pass(b, a, w, h, r, false)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(a, 0, w, 0, 0, w, h)
        return out
    }

    private fun at(l: Int, i: Int, w: Int, horiz: Boolean) = if (horiz) l * w + i else i * w + l

    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horiz: Boolean) {
        val n = if (horiz) w else h
        val lines = if (horiz) h else w
        val div = 2 * r + 1
        for (l in 0 until lines) {
            var sr = 0
            var sg = 0
            var sb = 0
            for (i in -r..r) {
                val p = src[at(l, i.coerceIn(0, n - 1), w, horiz)]
                sr += (p shr 16) and 255
                sg += (p shr 8) and 255
                sb += p and 255
            }
            for (i in 0 until n) {
                dst[at(l, i, w, horiz)] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val add = src[at(l, (i + r + 1).coerceAtMost(n - 1), w, horiz)]
                val sub = src[at(l, (i - r).coerceAtLeast(0), w, horiz)]
                sr += ((add shr 16) and 255) - ((sub shr 16) and 255)
                sg += ((add shr 8) and 255) - ((sub shr 8) and 255)
                sb += (add and 255) - (sub and 255)
            }
        }
    }
}
