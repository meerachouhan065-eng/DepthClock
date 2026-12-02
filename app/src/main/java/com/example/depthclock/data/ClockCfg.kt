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
    // style
    val glass: Boolean = true,        // false = solid
    val color: Int = Color.WHITE,     // solid colour
    // glass material
    val tint: Int = 0xFFB9B4F0.toInt(),
    val tintStrength: Float = 0.30f,
    val opacity: Float = 0.80f,
    val frost: Float = 0.35f,
    val blur: Float = 0.35f,
    val refraction: Float = 0.30f,
    val edge: Float = 0.60f,
    val reflection: Float = 0.35f,
    val shadow: Float = 0.15f
)
