package com.example.depthclock.data

object GlassPresets {
    val names = listOf(
        "Lavender frost", "Clear glass", "Smoked", "Rose tint", "Video Glass", "iOS Short",
        "iOS Long", "One UI Stretch", "ColorOS Flux", "HyperOS Mag", "OxygenOS", "Realme Flux"
    )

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
        5 -> c.copy(face = 0, stacked = false, stretchY = 0.90f, size = 0.16f,
            letterSpacing = -0.02f, dateFormat = 1, glass = true, tint = 0xFFFFFFFF.toInt(),
            tintStrength = 0.12f, blur = 0.55f, frost = 0.35f, refraction = 0.60f,
            edge = 0.85f, reflection = 0.50f, lift = 0.25f, opacity = 0.78f, autoColor = false)
        6 -> c.copy(face = 0, stacked = false, stretchY = 1.55f, size = 0.18f,
            weight = 700, letterSpacing = -0.02f, dateFormat = 1, glass = true,
            tint = 0xFFFFFFFF.toInt(), tintStrength = 0.12f, blur = 0.55f, frost = 0.35f,
            refraction = 0.60f, edge = 0.85f, reflection = 0.50f, lift = 0.25f,
            opacity = 0.78f, autoColor = false)
        7 -> c.copy(face = 1, stretchY = 1.40f, size = 0.22f,
            uiColumnVerticalGap = 0.22f, uiDigitGap = 0.44f, weight = 700, glass = true,
            tint = 0xFFE8EEFF.toInt(), tintStrength = 0.20f, frost = 0.55f, blur = 0.65f,
            edge = 0.75f, lift = 0.38f, opacity = 0.88f, autoColor = false)
        8 -> c.copy(face = 2, stacked = true, stretchY = 1.0f, size = 0.30f,
            lineSpacing = 0.54f, weight = 800, letterSpacing = -0.04f, glass = true,
            tint = 0xFFD8ECFF.toInt(), tintStrength = 0.24f, opacity = 0.90f, frost = 0.55f,
            blur = 0.65f, refraction = 0.45f, edge = 0.80f, reflection = 0.50f,
            shadow = 0.16f, lift = 0.42f, bgBlur = 0.22f, autoColor = false)
        9 -> c.copy(face = 3, stacked = true, stretchY = 1.15f, size = 0.27f,
            lineSpacing = 0.56f, weight = 800, letterSpacing = -0.03f, glass = true,
            tint = 0xFFFFFFFF.toInt(), tintStrength = 0.16f, opacity = 0.88f, frost = 0.50f,
            blur = 0.70f, edge = 0.75f, lift = 0.35f, bgBlur = 0.30f, autoColor = false)
        10 -> c.copy(face = 4, stacked = false, stretchY = 0.95f, size = 0.16f,
            weight = 700, letterSpacing = -0.02f, glass = true, tint = 0xFFFFFFFF.toInt(),
            tintStrength = 0.14f, opacity = 0.84f, frost = 0.45f, blur = 0.68f,
            edge = 0.78f, lift = 0.32f, bgBlur = 0.18f, autoColor = false)
        else -> c.copy(
            face = 5, stacked = true, stretchY = 0.88f, size = 0.31f,
            lineSpacing = 0.52f, weight = 800, letterSpacing = -0.04f, glass = true,
            tint = 0xFFEAF6FF.toInt(), tintStrength = 0.22f, opacity = 0.90f, frost = 0.52f,
            blur = 0.60f, edge = 0.82f, lift = 0.40f, bgBlur = 0.15f, autoColor = false
        )
    }
}
