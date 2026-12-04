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
            face = p.getInt("face", d.face),
            uiColumnVerticalGap = p.getFloat("uiColumnVerticalGap", p.getFloat("uiRowGap", d.uiColumnVerticalGap)),
            uiDigitGap = p.getFloat("uiDigitGap", d.uiDigitGap),
            dateScale = p.getFloat("dateScale", d.dateScale),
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
            gradeExposure = p.getFloat("gradeExposure", d.gradeExposure),
            gradeContrast = p.getFloat("gradeContrast", d.gradeContrast),
            gradeSaturation = p.getFloat("gradeSaturation", d.gradeSaturation),
            gradeHue = p.getFloat("gradeHue", d.gradeHue),
            gradeTemp = p.getFloat("gradeTemp", d.gradeTemp),
            gradeTint = p.getFloat("gradeTint", d.gradeTint),
            tilt = p.getBoolean("tilt", d.tilt),
            tiltSmooth = p.getFloat("tiltSmooth", d.tiltSmooth),
            tiltInvert = p.getBoolean("tiltInvert", d.tiltInvert)
        )
    }

    fun save(c: Context, g: ClockCfg) {
        prefs(c).edit()
            .putFloat("x", g.x).putFloat("y", g.y).putFloat("size", g.size)
            .putFloat("lineSpacing", g.lineSpacing)
            .putBoolean("stacked", g.stacked).putBoolean("h24", g.h24)
            .putBoolean("showDate", g.showDate)
            .putInt("font", g.font).putInt("weight", g.weight).putInt("width", g.width)
            .putInt("face", g.face)
            .putFloat("uiColumnVerticalGap", g.uiColumnVerticalGap)
            .putFloat("uiDigitGap", g.uiDigitGap)
            .putFloat("dateScale", g.dateScale)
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
            .putFloat("gradeExposure", g.gradeExposure).putFloat("gradeContrast", g.gradeContrast)
            .putFloat("gradeSaturation", g.gradeSaturation).putFloat("gradeHue", g.gradeHue)
            .putFloat("gradeTemp", g.gradeTemp).putFloat("gradeTint", g.gradeTint)
            .putBoolean("tilt", g.tilt).putFloat("tiltSmooth", g.tiltSmooth)
            .putBoolean("tiltInvert", g.tiltInvert)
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

    fun sideCount(c: Context, side: String): Int = prefs(c).getInt("tilt_${side}_count", 0).coerceIn(0, 8)

    fun loadSideImages(c: Context, side: String): List<Bitmap> = (0 until sideCount(c, side)).mapNotNull { index ->
        val file = sideFile(c, side, index)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 960) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    fun addSideImage(c: Context, side: String, bitmap: Bitmap) {
        val count = sideCount(c, side)
        if (count >= 8) return
        val scale = minOf(1f, 960f / maxOf(bitmap.width, bitmap.height))
        val stored = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true) else bitmap
        sideFile(c, side, count).outputStream().use { stored.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        if (stored !== bitmap) stored.recycle()
        val version = prefs(c).getLong("imgVer", 0L) + 1L
        prefs(c).edit().putInt("tilt_${side}_count", count + 1).putLong("imgVer", version).apply()
    }

    fun removeSideImage(c: Context, side: String, index: Int) {
        val count = sideCount(c, side)
        if (index !in 0 until count) return
        for (i in index until count - 1) sideFile(c, side, i + 1).copyTo(sideFile(c, side, i), overwrite = true)
        sideFile(c, side, count - 1).delete()
        prefs(c).edit().putInt("tilt_${side}_count", count - 1)
            .putLong("imgVer", prefs(c).getLong("imgVer", 0L) + 1L).apply()
    }

    fun moveSideImage(c: Context, side: String, index: Int, delta: Int) {
        val count = sideCount(c, side); val target = index + delta
        if (index !in 0 until count || target !in 0 until count) return
        val a = sideFile(c, side, index); val b = sideFile(c, side, target)
        val tmp = File(c.filesDir, "tilt_${side}_swap.tmp")
        a.copyTo(tmp, overwrite = true); b.copyTo(a, overwrite = true); tmp.copyTo(b, overwrite = true); tmp.delete()
        prefs(c).edit().putLong("imgVer", prefs(c).getLong("imgVer", 0L) + 1L).apply()
    }
}
