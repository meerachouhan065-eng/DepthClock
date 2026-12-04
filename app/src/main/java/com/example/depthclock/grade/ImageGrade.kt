package com.example.depthclock.grade

import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import com.example.depthclock.data.ClockCfg
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Basic colour grading (ColorMatrix). Background, subject cutout aur glass ka backdrop teeno par same lagta hai
 * (fit bitmaps mein ek baar bake hota hai), isliye subject ke kinaaron par halo nahi aata.
 * Order: exposure -> temperature/tint -> saturation -> hue -> contrast.
 */
object ImageGrade {

    fun isIdentity(c: ClockCfg) =
        c.gradeExposure == 0f && c.gradeContrast == 1f && c.gradeSaturation == 1f &&
            c.gradeHue == 0f && c.gradeTemp == 0f && c.gradeTint == 0f

    /** Cache key: grade badle to fitted bitmaps dobara bante hain. */
    fun key(c: ClockCfg) =
        "g:${c.gradeExposure}:${c.gradeContrast}:${c.gradeSaturation}:${c.gradeHue}:${c.gradeTemp}:${c.gradeTint}"

    fun filter(c: ClockCfg): ColorFilter? {
        if (isIdentity(c)) return null
        val m = ColorMatrix()

        // exposure (stops)
        val e = 2f.pow(c.gradeExposure)
        if (c.gradeExposure != 0f) m.postConcat(gain(e, e, e))

        // temperature (warm = +) / tint (magenta = +)
        if (c.gradeTemp != 0f || c.gradeTint != 0f) {
            val r = 1f + 0.20f * c.gradeTemp
            val b = 1f - 0.20f * c.gradeTemp
            val g = 1f - 0.15f * c.gradeTint
            m.postConcat(gain(r, g, b))
        }

        // saturation
        if (c.gradeSaturation != 1f) {
            val s = ColorMatrix()
            s.setSaturation(c.gradeSaturation)
            m.postConcat(s)
        }

        // hue rotate (degrees)
        if (c.gradeHue != 0f) m.postConcat(hueRotate(c.gradeHue))

        // contrast around mid-grey
        if (c.gradeContrast != 1f) {
            val k = c.gradeContrast
            val t = 128f * (1f - k)
            m.postConcat(ColorMatrix(floatArrayOf(
                k, 0f, 0f, 0f, t,
                0f, k, 0f, 0f, t,
                0f, 0f, k, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )))
        }
        return ColorMatrixColorFilter(m)
    }

    private fun gain(r: Float, g: Float, b: Float) = ColorMatrix(floatArrayOf(
        r, 0f, 0f, 0f, 0f,
        0f, g, 0f, 0f, 0f,
        0f, 0f, b, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    ))

    private fun hueRotate(deg: Float): ColorMatrix {
        val a = Math.toRadians(deg.toDouble())
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        return ColorMatrix(floatArrayOf(
            0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
            0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
            0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        ))
    }
}
