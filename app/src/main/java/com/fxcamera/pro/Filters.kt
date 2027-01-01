package com.fxcamera.pro

import android.graphics.ColorMatrix

object Filters {
    // s = saturation, r/g/b = tint, c = contrast, l = lift
    private fun f(s: Float = 1f, r: Float = 1f, g: Float = 1f, b: Float = 1f, c: Float = 1f, l: Float = 0f): ColorMatrix {
        val m = ColorMatrix()
        m.setSaturation(s)
        val t = 128f * (1 - c) + l
        m.postConcat(ColorMatrix(floatArrayOf(
            r * c, 0f, 0f, 0f, t,
            0f, g * c, 0f, 0f, t,
            0f, 0f, b * c, 0f, t,
            0f, 0f, 0f, 1f, 0f)))
        return m
    }

    val all: List<Pair<String, ColorMatrix>> = listOf(
        "Natural" to f(), "Vivid" to f(1.4f), "Muted" to f(0.6f),
        "Warm" to f(r = 1.12f, g = 1.02f, b = 0.9f), "Cool" to f(r = 0.9f, b = 1.14f),
        "High contrast" to f(c = 1.35f), "Low contrast" to f(c = 0.75f),
        "Faded" to f(0.8f, c = 0.82f, l = 12f), "Matte" to f(0.9f, c = 0.85f, l = 20f),
        "Mono" to f(0f), "Noir" to f(0f, c = 1.5f), "Soft mono" to f(0f, c = 0.8f, l = 10f),
        "Sepia" to f(0f, 1.15f, 1f, 0.75f, l = 8f),
        "Golden hour" to f(1.15f, 1.18f, 1.04f, 0.84f),
        "Cinematic" to f(0.85f, 1.03f, 1f, 1.06f, 1.18f),
        "Bleach bypass" to f(0.4f, c = 1.35f), "Tungsten" to f(r = 0.85f, b = 1.2f),
        "Daylight" to f(1.05f, 1.03f, 1.02f, 0.98f, l = 4f), "Fluorescent" to f(g = 0.92f, b = 1.04f),
        "Autumn" to f(1.1f, 1.15f, 0.98f, 0.82f), "Spring pastel" to f(0.75f, 1.05f, 1.06f, 1.02f, 0.85f, 18f),
        "Winter" to f(0.75f, 0.94f, 1f, 1.15f, l = 8f), "Sunset" to f(1.2f, 1.2f, 0.95f, 0.88f),
        "Sunrise" to f(1.05f, 1.12f, 1.02f, 0.96f, l = 10f), "Moonlight" to f(0.45f, 0.8f, 0.9f, 1.2f, l = -12f),
        "Ocean" to f(1.15f, 0.88f, 1.04f, 1.16f), "Foliage" to f(1.2f, 0.96f, 1.14f, 0.94f),
        "Desert" to f(0.9f, 1.14f, 1.05f, 0.88f, 1.08f), "Night city" to f(1.35f, 1f, 0.94f, 1.18f, 1.2f, -8f),
        "1970s" to f(0.8f, 1.12f, 1.03f, 0.8f, 0.9f, 14f), "1980s" to f(1.3f, 1.1f, 0.95f, 1.1f, 1.08f),
        "Soft portrait" to f(0.95f, 1.05f, 1.01f, 0.98f, 0.92f, 10f)
    )
}
