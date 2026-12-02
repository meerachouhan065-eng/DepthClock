package com.example.depthclock

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.File

data class ClockCfg(
    val x: Float = 0.5f,        // clock centre, fraction of width
    val y: Float = 0.30f,       // clock centre, fraction of height
    val size: Float = 0.14f,    // font size, fraction of height
    val color: Int = Color.WHITE,
    val font: Int = 0,
    val stacked: Boolean = true,
    val h24: Boolean = true,
    val showDate: Boolean = true
)

object Store {
    fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    fun load(c: Context): ClockCfg {
        val p = prefs(c); val d = ClockCfg()
        return ClockCfg(
            p.getFloat("x", d.x), p.getFloat("y", d.y), p.getFloat("size", d.size),
            p.getInt("color", d.color), p.getInt("font", d.font),
            p.getBoolean("stacked", d.stacked), p.getBoolean("h24", d.h24),
            p.getBoolean("showDate", d.showDate)
        )
    }

    fun save(c: Context, g: ClockCfg) {
        prefs(c).edit()
            .putFloat("x", g.x).putFloat("y", g.y).putFloat("size", g.size)
            .putInt("color", g.color).putInt("font", g.font)
            .putBoolean("stacked", g.stacked).putBoolean("h24", g.h24)
            .putBoolean("showDate", g.showDate).apply()
    }

    private fun bgFile(c: Context) = File(c.filesDir, "bg.jpg")
    private fun fgFile(c: Context) = File(c.filesDir, "fg.png")

    fun saveImages(c: Context, bg: Bitmap, fg: Bitmap) {
        bgFile(c).outputStream().use { bg.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        fgFile(c).outputStream().use { fg.compress(Bitmap.CompressFormat.PNG, 100, it) }
        prefs(c).edit().putLong("imgVer", System.currentTimeMillis()).apply()   // wallpaper ko reload signal
    }

    fun loadImages(c: Context): Pair<Bitmap, Bitmap>? {
        if (!bgFile(c).exists() || !fgFile(c).exists()) return null
        val b = BitmapFactory.decodeFile(bgFile(c).path) ?: return null
        val f = BitmapFactory.decodeFile(fgFile(c).path) ?: return null
        return b to f
    }
}
