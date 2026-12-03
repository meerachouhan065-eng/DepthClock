package com.example.depthclock.data

import android.graphics.Color

/** Defaults = reference-style preset (bada stacked glass clock, left-of-centre). */
data class ClockCfg(
    // layout
    val x: Float = 0.30f,
    val y: Float = 0.30f,
    val size: Float = 0.27f,          // font size, fraction of screen height
    val lineSpacing: Float = 0.60f,   // stacked line pitch, fraction of font size
    val stacked: Boolean = true,
    val h24: Boolean = true,
    val showDate: Boolean = true,
    // font
    val font: Int = 2,
    val weight: Int = 300,            // variable fonts only
    val width: Int = 100,             // variable fonts only (Roboto Flex has a width axis)
    val face: Int = 0,                // 0 = classic, 1 = One UI inspired staggered digits
    val uiRowGap: Float = 0.60f,       // One UI face: vertical distance between HH and MM, in digit sizes
    val uiDigitGap: Float = 0.55f,     // One UI face: horizontal distance between digits in each pair
    val uiStaggerX: Float = 0.18f,     // One UI face: lower pair horizontal offset, in digit sizes
    val dateScale: Float = 0.10f,      // compact date size, fraction of clock digit size
    val dateOffsetY: Float = -0.06f,   // date baseline offset from digit bounds, in digit sizes
    // style
    val glass: Boolean = true,        // false = solid
    val color: Int = Color.WHITE,     // solid colour
    val autoColor: Boolean = true,    // adapt to the wallpaper; false keeps manual colors
    // glass material
    val tint: Int = 0xFFB9B4F0.toInt(),
    val tintStrength: Float = 0.42f,
    val opacity: Float = 0.85f,
    val frost: Float = 0.45f,
    val blur: Float = 0.35f,
    val refraction: Float = 0.30f,
    val edge: Float = 0.60f,
    val reflection: Float = 0.35f,
    val shadow: Float = 0.15f,
    val lift: Float = 0.35f,          // glass ke andar brightness (dark backgrounds ke liye)
    // tilt / parallax
    val tilt: Boolean = true,
    val tiltImage: Float = 0.5f,      // image (bg+subject) kitni hilegi
    val tiltClock: Float = 0.8f,      // clock kitna hilega (image ke ulte)
    val tiltSmooth: Float = 0.5f,     // zyada = zyada smooth/slow
    val tiltInvert: Boolean = false
)
