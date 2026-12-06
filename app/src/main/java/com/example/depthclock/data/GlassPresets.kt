package com.example.depthclock.data

object GlassPresets {
    val names = listOf("Lavender frost", "Clear glass", "Smoked", "Rose tint", "Video Glass", "ColorOS Flux")

    fun apply(c: ClockCfg, i: Int): ClockCfg = when (i) {
        0 -> c.copy(glass = true, tint = 0xFFB9B4F0.toInt(), tintStrength = 0.42f, opacity = 0.85f,
            frost = 0.45f, blur = 0.35f, refraction = 0.30f, edge = 0.60f, reflection = 0.35f,
            shadow = 0.15f, lift = 0.35f, autoColor = false)
        1 -> c.copy(glass = true, tint = 0xFFFFFFFF.toInt(), tintStrength = 0.08f, opacity = 0.55f,
            frost = 0.12f, blur = 0.15f, refraction = 0.60f, edge = 0.80f, reflection = 0.45f,
            shadow = 0.10f, lift = 0.10f, autoColor = false)
        2 -> c.copy(glass = true, tint = 0xFF2A2C36.toInt(), tintStrength = 0.55f, opacity = 0.85f,
            frost = 0.25f, blur = 0.40f, refraction = 0.30f, edge = 0.50f, reflection = 0.30f,
            shadow = 0.20f, lift = 0.0f, autoColor = false)
        3 -> c.copy(glass = true, tint = 0xFFF0B8CF.toInt(), tintStrength = 0.50f, opacity = 0.80f,
            frost = 0.35f, blur = 0.30f, refraction = 0.30f, edge = 0.60f, reflection = 0.35f,
            shadow = 0.15f, lift = 0.30f, autoColor = false)
        4 -> c.copy(glass = true, weight = 650, letterSpacing = -0.02f, size = 0.24f,
            lineSpacing = 0.56f, uiColumnVerticalGap = 0.20f, uiDigitGap = 0.44f, autoColor = false)
        else -> c.copy(
            face = 2, stacked = true, showDate = true, autoColor = false,
            size = 0.30f, lineSpacing = 0.54f, weight = 800, letterSpacing = -0.04f,
            dateScale = 0.10f, dateOffsetY = -0.08f, dateOffsetX = 0f,
            glass = true, tint = 0xFFD8ECFF.toInt(), tintStrength = 0.24f, opacity = 0.90f,
            frost = 0.55f, blur = 0.65f, refraction = 0.45f, edge = 0.80f,
            reflection = 0.50f, shadow = 0.16f, lift = 0.42f, bgBlur = 0.22f
        )
    }
}
