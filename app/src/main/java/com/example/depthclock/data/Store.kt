package com.example.depthclock.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

object Store {
    fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    fun load(c: Context): ClockCfg {
        val p = prefs(c)
        val d = ClockCfg()
        return ClockCfg(
            x = p.getFloat("x", d.x),
            y = p.getFloat("y", d.y),
            size = p.getFloat("size", d.size),
            lineSpacing = p.getFloat("lineSpacing", d.lineSpacing),
            stacked = p.getBoolean("stacked", d.stacked),
            h24 = p.getBoolean("h24", d.h24),
            showDate = p.getBoolean("showDate", d.showDate),
            font = p.getInt("font", d.font),
            weight = p.getInt("weight", d.weight),
            width = p.getInt("width", d.width),
            letterSpacing = p.getFloat("letterSpacing", d.letterSpacing),
            greeting = p.getString("greeting", d.greeting) ?: d.greeting,
            face = p.getInt("face", d.face),
            uiColumnVerticalGap = p.getFloat("uiColumnVerticalGap", p.getFloat("uiRowGap", d.uiColumnVerticalGap)),
            uiDigitGap = p.getFloat("uiDigitGap", d.uiDigitGap),
            dateScale = p.getFloat("dateScale", d.dateScale),
            dateFormat = p.getInt("dateFormat", d.dateFormat),
            dateOffsetY = p.getFloat("dateOffsetY", d.dateOffsetY),
            dateOffsetX = p.getFloat("dateOffsetX", d.dateOffsetX),
            glass = p.getBoolean("glass", d.glass),
            color = p.getInt("color", d.color),
            autoColor = p.getBoolean("autoColor", d.autoColor),
            depthEnabled = p.getBoolean("depthEnabled", d.depthEnabled),
            tint = p.getInt("tint", d.tint),
            tintStrength = p.getFloat("tintStrength", d.tintStrength),
            opacity = p.getFloat("opacity", d.opacity),
            frost = p.getFloat("frost", d.frost),
            blur = p.getFloat("blur", d.blur),
            refraction = p.getFloat("refraction", d.refraction),
            edge = p.getFloat("edge", d.edge),
            reflection = p.getFloat("reflection", d.reflection),
            shadow = p.getFloat("shadow", d.shadow),
            lift = p.getFloat("lift", d.lift),
            bgBlur = p.getFloat("bgBlur", d.bgBlur),
            stretchY = p.getFloat("stretchY", d.stretchY),
            gradeExposure = p.getFloat("gradeExposure", d.gradeExposure),
            gradeContrast = p.getFloat("gradeContrast", d.gradeContrast),
            gradeSaturation = p.getFloat("gradeSaturation", d.gradeSaturation),
            gradeHue = p.getFloat("gradeHue", d.gradeHue),
            gradeTemp = p.getFloat("gradeTemp", d.gradeTemp),
            gradeTint = p.getFloat("gradeTint", d.gradeTint),
            tilt = p.getBoolean("tilt", d.tilt),
            tiltSmooth = p.getFloat("tiltSmooth", d.tiltSmooth),
            tiltInvert = p.getBoolean("tiltInvert", d.tiltInvert),
            parallax = p.getBoolean("parallax", d.parallax),
            tiltRangeDegrees = p.getFloat("tiltRangeDegrees", d.tiltRangeDegrees)
        )
    }

    fun save(c: Context, g: ClockCfg) {
        prefs(c).edit()
            .putFloat("x", g.x).putFloat("y", g.y).putFloat("size", g.size)
            .putFloat("lineSpacing", g.lineSpacing)
            .putBoolean("stacked", g.stacked).putBoolean("h24", g.h24)
            .putBoolean("showDate", g.showDate)
            .putInt("font", g.font).putInt("weight", g.weight).putInt("width", g.width)
            .putFloat("letterSpacing", g.letterSpacing).putString("greeting", g.greeting)
            .putInt("face", g.face)
            .putFloat("uiColumnVerticalGap", g.uiColumnVerticalGap)
            .putFloat("uiDigitGap", g.uiDigitGap)
            .putFloat("dateScale", g.dateScale)
            .putInt("dateFormat", g.dateFormat)
            .putFloat("dateOffsetY", g.dateOffsetY)
            .putFloat("dateOffsetX", g.dateOffsetX)
            .putBoolean("glass", g.glass).putInt("color", g.color)
            .putBoolean("autoColor", g.autoColor)
            .putBoolean("depthEnabled", g.depthEnabled)
            .putInt("tint", g.tint).putFloat("tintStrength", g.tintStrength)
            .putFloat("opacity", g.opacity).putFloat("frost", g.frost)
            .putFloat("blur", g.blur).putFloat("refraction", g.refraction)
            .putFloat("edge", g.edge).putFloat("reflection", g.reflection)
            .putFloat("shadow", g.shadow)
            .putFloat("lift", g.lift)
            .putFloat("bgBlur", g.bgBlur)
            .putFloat("stretchY", g.stretchY)
            .putFloat("gradeExposure", g.gradeExposure).putFloat("gradeContrast", g.gradeContrast)
            .putFloat("gradeSaturation", g.gradeSaturation).putFloat("gradeHue", g.gradeHue)
            .putFloat("gradeTemp", g.gradeTemp).putFloat("gradeTint", g.gradeTint)
            .putBoolean("tilt", g.tilt).putFloat("tiltSmooth", g.tiltSmooth)
            .putBoolean("tiltInvert", g.tiltInvert)
            .putBoolean("parallax", g.parallax)
            .putFloat("tiltRangeDegrees", g.tiltRangeDegrees)
            .apply()
    }

    private fun bgFile(c: Context) = File(c.filesDir, "bg.png")
    private fun fgFile(c: Context) = File(c.filesDir, "fg.png")

    fun saveImages(c: Context, bg: Bitmap, fg: Bitmap) {
        bgFile(c).outputStream().use { bg.compress(Bitmap.CompressFormat.PNG, 100, it) }
        fgFile(c).outputStream().use { fg.compress(Bitmap.CompressFormat.PNG, 100, it) }
        prefs(c).edit().putLong("imgVer", System.currentTimeMillis()).apply()
    }

    fun loadImages(c: Context): Pair<Bitmap, Bitmap>? {
        if (!bgFile(c).exists() || !fgFile(c).exists()) return null
        val b = BitmapFactory.decodeFile(bgFile(c).path) ?: return null
        val f = BitmapFactory.decodeFile(fgFile(c).path) ?: return null
        return b to f
    }

    private fun sideFile(c: Context, side: String, index: Int) = File(c.filesDir, "tilt_${side}_$index.jpg")
    private fun sideFgFile(c: Context, side: String, index: Int) = File(c.filesDir, "tilt_${side}_${index}_fg.png")

    fun sideCount(c: Context, side: String): Int = prefs(c).getInt("tilt_${side}_count", 0).coerceIn(0, 8)

    private fun bump(c: Context) = prefs(c).getLong("imgVer", 0L) + 1L

    /** UI ke liye chhote thumbnails (full images nahi). */
    fun loadSideImages(c: Context, side: String): List<Bitmap> = (0 until sideCount(c, side)).mapNotNull { index ->
        val file = sideFile(c, side, index)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 256) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun decodeCapped(path: String, cap: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > cap) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Ek side version: background + subject cutout (cutout na ho to null). Full quality (long edge <= 2600). */
    fun loadSideVersion(c: Context, side: String, index: Int): Pair<Bitmap, Bitmap?>? {
        val bg = decodeCapped(sideFile(c, side, index).path, 2600) ?: return null
        val fgFile = sideFgFile(c, side, index)
        val fg = if (fgFile.exists()) decodeCapped(fgFile.path, 2600) else null
        return bg to fg
    }

    fun addSideVersion(c: Context, side: String, bg: Bitmap, fg: Bitmap) {
        val count = sideCount(c, side)
        if (count >= 8) return
        sideFile(c, side, count).outputStream().use { bg.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        sideFgFile(c, side, count).outputStream().use { fg.compress(Bitmap.CompressFormat.PNG, 100, it) }
        prefs(c).edit().putInt("tilt_${side}_count", count + 1).putLong("imgVer", bump(c)).apply()
    }

    fun removeSideImage(c: Context, side: String, index: Int) {
        val count = sideCount(c, side)
        if (index !in 0 until count) return
        for (i in index until count - 1) {
            sideFile(c, side, i + 1).copyTo(sideFile(c, side, i), overwrite = true)
            val nextFg = sideFgFile(c, side, i + 1)
            if (nextFg.exists()) nextFg.copyTo(sideFgFile(c, side, i), overwrite = true) else sideFgFile(c, side, i).delete()
        }
        sideFile(c, side, count - 1).delete()
        sideFgFile(c, side, count - 1).delete()
        prefs(c).edit().putInt("tilt_${side}_count", count - 1).putLong("imgVer", bump(c)).apply()
    }

    fun moveSideImage(c: Context, side: String, index: Int, delta: Int) {
        val count = sideCount(c, side)
        val target = index + delta
        if (index !in 0 until count || target !in 0 until count) return
        swap(sideFile(c, side, index), sideFile(c, side, target), c)
        swap(sideFgFile(c, side, index), sideFgFile(c, side, target), c)
        prefs(c).edit().putLong("imgVer", bump(c)).apply()
    }

    private fun swap(a: File, b: File, c: Context) {
        val tmp = File(c.filesDir, "tilt_swap.tmp")
        val aHas = a.exists()
        val bHas = b.exists()
        if (aHas) a.copyTo(tmp, overwrite = true)
        if (bHas) b.copyTo(a, overwrite = true) else a.delete()
        if (aHas) tmp.copyTo(b, overwrite = true) else b.delete()
        tmp.delete()
    }
}
