package com.fxcamera.pro

import android.graphics.ColorMatrix

object Filters {
    private fun sat(s: Float) = ColorMatrix().apply { setSaturation(s) }
    private fun adjust(r: Float, g: Float, b: Float, c: Float = 1f, lift: Float = 0f): ColorMatrix {
        val t = 128f * (1 - c) + lift
        return ColorMatrix(floatArrayOf(
            r * c, 0f, 0f, 0f, t,
            0f, g * c, 0f, 0f, t,
            0f, 0f, b * c, 0f, t,
            0f, 0f, 0f, 1f, 0f))
    }
    private fun mix(a: ColorMatrix, b: ColorMatrix) = ColorMatrix(a).apply { postConcat(b) }

    val all: List<Pair<String, ColorMatrix>> = listOf(
        "Natural" to ColorMatrix(),
        "Vivid" to sat(1.4f),
        "Muted" to sat(0.6f),
        "Warm" to adjust(1.12f, 1.02f, 0.9f),
        "Cool" to adjust(0.9f, 1.0f, 1.14f),
        "High contrast" to adjust(1f, 1f, 1f, 1.35f),
        "Faded" to mix(sat(0.8f), adjust(1f, 1f, 1f, 0.82f, 12f)),
        "Mono" to sat(0f),
        "Noir" to mix(sat(0f), adjust(1f, 1f, 1f, 1.5f)),
        "Sepia" to mix(sat(0f), adjust(1.15f, 1.0f, 0.75f, 1f, 8f)),
        "Golden hour" to mix(sat(1.15f), adjust(1.18f, 1.04f, 0.84f)),
        "Cinematic" to mix(sat(0.85f), adjust(1.03f, 1.0f, 1.06f, 1.18f))
    )
}
