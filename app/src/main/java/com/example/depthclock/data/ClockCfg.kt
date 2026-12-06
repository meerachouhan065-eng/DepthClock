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
    val font: Int = 7,                // bundled Plus Jakarta Sans variable (after 7 system faces)
    val weight: Int = 800,            // bold geometric clock numerals
    val width: Int = 100,             // variable fonts only (Roboto Flex has a width axis)
    val letterSpacing: Float = -0.02f,
    val greeting: String = "",
    val face: Int = 0,                // 0 = classic, 1 = One UI inspired staggered digits
    val uiColumnVerticalGap: Float = 0.30f, // One UI face: left pair down / right pair up, in digit sizes
    val uiDigitGap: Float = 0.55f,     // One UI face: horizontal distance between digit columns
    val dateScale: Float = 0.10f,      // compact date size, fraction of clock digit size
    val dateFormat: Int = 0,           // 0 = two lines, 1 = EEE, MMM d, 2 = EEE MM/dd
    val dateOffsetY: Float = -0.06f,   // date baseline offset from digit bounds, in digit sizes
    val dateOffsetX: Float = 0f,        // date horizontal offset from clock's left edge, in digit sizes
    // style
    val glass: Boolean = true,        // false = solid
    val color: Int = Color.WHITE,     // solid colour
    val autoColor: Boolean = true,    // adapt to the wallpaper; false keeps manual colors
    val depthEnabled: Boolean = true,  // false draws the clock above the subject cutout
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
    val bgBlur: Float = 0f,           // depth-of-field blur behind the sharp subject
    val stretchY: Float = 1.0f,       // clock glyph height multiplier; width is compensated
    // image grading (background + subject + glass backdrop)
    val gradeExposure: Float = 0f,    // stops, -1..1
    val gradeContrast: Float = 1f,
    val gradeSaturation: Float = 1f,
    val gradeHue: Float = 0f,         // degrees
    val gradeTemp: Float = 0f,        // cool -1 .. warm +1
    val gradeTint: Float = 0f,        // green -1 .. magenta +1
    // Tilt-driven wallpaper changes; clock stays fixed.
    val tilt: Boolean = true,
    val tiltSmooth: Float = 0.5f,     // zyada = zyada smooth/slow
    val tiltInvert: Boolean = false,
    val parallax: Boolean = false,
    val tiltRangeDegrees: Float = 90f
)
