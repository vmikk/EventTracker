package dev.vmikk.eventtracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class EventTypePaletteTest {
    private val colors = EventTypePalette.colors

    @Test
    fun `next color is the first unused one`() {
        assertEquals(colors[0], EventTypePalette.nextColor(emptyList()))
        assertEquals(colors[2], EventTypePalette.nextColor(listOf(colors[1], colors[0], colors[5])))
    }

    @Test
    fun `deleting a default type does not make the next color repeat`() {
        // Workout, Social and Alcohol remain after Study is deleted; index 3 is Alcohol's color.
        val used = listOf(colors[9], colors[13], colors[3])
        assertEquals(colors[0], EventTypePalette.nextColor(used))
    }

    @Test
    fun `custom colors do not use up the palette`() {
        assertEquals(colors[0], EventTypePalette.nextColor(listOf(0xFF123456.toInt())))
    }

    @Test
    fun `full palette falls back to the least used color`() {
        assertEquals(colors[0], EventTypePalette.nextColor(colors))
        assertEquals(colors[2], EventTypePalette.nextColor(colors + colors[0] + colors[1]))
    }
}
