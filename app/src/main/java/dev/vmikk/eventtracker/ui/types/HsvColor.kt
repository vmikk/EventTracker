package dev.vmikk.eventtracker.ui.types

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Pure HSV model for the custom color picker. [hue] is 0..360, [saturation] and [value] 0..1. */
data class HsvColor(val hue: Float, val saturation: Float, val value: Float) {

    /** Opaque ARGB int. */
    fun toArgb(): Int {
        val h = hue.coerceIn(0f, MAX_HUE)
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val chroma = v * s
        val x = chroma * (1f - abs((h / SECTOR) % 2f - 1f))
        val m = v - chroma
        val (r, g, b) = when ((h / SECTOR).toInt()) {
            0 -> Triple(chroma, x, 0f)
            1 -> Triple(x, chroma, 0f)
            2 -> Triple(0f, chroma, x)
            3 -> Triple(0f, x, chroma)
            4 -> Triple(x, 0f, chroma)
            else -> Triple(chroma, 0f, x)
        }
        return OPAQUE or (channel(r + m) shl RED_SHIFT) or (channel(g + m) shl GREEN_SHIFT) or channel(b + m)
    }

    companion object {
        private const val MAX_HUE = 360f
        private const val SECTOR = 60f
        private const val OPAQUE = 0xFF shl 24
        private const val RED_SHIFT = 16
        private const val GREEN_SHIFT = 8
        private const val CHANNEL_MAX = 255f
        private const val BYTE = 0xFF

        private fun channel(v: Float): Int = (v.coerceIn(0f, 1f) * CHANNEL_MAX).roundToInt()

        fun fromArgb(argb: Int): HsvColor {
            val r = (argb shr RED_SHIFT and BYTE) / CHANNEL_MAX
            val g = (argb shr GREEN_SHIFT and BYTE) / CHANNEL_MAX
            val b = (argb and BYTE) / CHANNEL_MAX
            val maxC = max(r, max(g, b))
            val delta = maxC - min(r, min(g, b))
            val hue = when {
                delta == 0f -> 0f
                maxC == r -> SECTOR * (((g - b) / delta) % 6f)
                maxC == g -> SECTOR * ((b - r) / delta + 2f)
                else -> SECTOR * ((r - g) / delta + 4f)
            }
            return HsvColor(
                hue = if (hue < 0f) hue + MAX_HUE else hue,
                saturation = if (maxC == 0f) 0f else delta / maxC,
                value = maxC,
            )
        }
    }
}
