package dev.vmikk.eventtracker.ui.types

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HsvColorTest {
    @Test
    fun `primary colors convert to argb`() {
        assertEquals(0xFFFF0000.toInt(), HsvColor(0f, 1f, 1f).toArgb())
        assertEquals(0xFF00FF00.toInt(), HsvColor(120f, 1f, 1f).toArgb())
        assertEquals(0xFF0000FF.toInt(), HsvColor(240f, 1f, 1f).toArgb())
        assertEquals(0xFFFFFFFF.toInt(), HsvColor(0f, 0f, 1f).toArgb())
        assertEquals(0xFF000000.toInt(), HsvColor(0f, 0f, 0f).toArgb())
    }

    @Test
    fun `argb round trips within one step`() {
        val argb = 0xFF1E88E5.toInt()
        val back = HsvColor.fromArgb(argb).toArgb()
        listOf(16, 8, 0).forEach { shift ->
            val diff = ((argb shr shift) and 0xFF) - ((back shr shift) and 0xFF)
            assertTrue(kotlin.math.abs(diff) <= 1)
        }
    }

    @Test
    fun `hue 360 does not overflow`() {
        assertEquals(0xFFFF0000.toInt(), HsvColor(360f, 1f, 1f).toArgb())
    }
}
