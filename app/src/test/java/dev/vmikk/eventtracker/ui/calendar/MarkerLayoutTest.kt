package dev.vmikk.eventtracker.ui.calendar

import dev.vmikk.eventtracker.ui.components.firstGrapheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkerLayoutTest {
    private fun markers(count: Int) = List(count) { MarkerUi.Custom("c$it", "entry $it") }

    @Test
    fun `badge is shown whenever entries are hidden`() {
        for (capacity in 1..6) {
            for (count in 0..6) {
                for (overflow in 0..3) {
                    val fitted = fitMarkers(markers(count), overflow, capacity)
                    val hidden = count + overflow - fitted.shown.size
                    assertEquals("c=$capacity n=$count o=$overflow", hidden, fitted.overflow)
                    if (hidden > 0) {
                        // shown markers + one badge slot never exceed the capacity
                        assertTrue(fitted.shown.size + 1 <= capacity)
                    }
                }
            }
        }
    }

    @Test
    fun `one slot only shows the badge`() {
        val fitted = fitMarkers(markers(2), 0, 1)
        assertEquals(0, fitted.shown.size)
        assertEquals(2, fitted.overflow)
    }

    @Test
    fun `font 200 percent leaves a single column and row in a minimum height cell`() {
        // 58 dp wide cell, 112 dp high (56 dp * 2): inner 48 x 102 dp; markers are 32 dp, number badge 40 dp.
        assertEquals(1, markerColumns(48f, 32f, 2f))
        assertEquals(1, markerRows(102f - 40f - 2f, 32f, 2f))
        // so one slot: the cell must still show "+N" for a day with several entries.
        assertEquals(1, markerCapacity(48f, 60f, 32f, 2f))
    }

    @Test
    fun `rows are limited to two`() {
        assertEquals(2, markerRows(500f, 16f, 2f))
        assertEquals(0, markerRows(10f, 16f, 2f))
        assertEquals(0, markerColumns(10f, 16f, 2f))
    }

    @Test
    fun `first grapheme is the first user perceived character, upper-cased`() {
        assertEquals("A", firstGrapheme("alcohol"))
        assertEquals("Ñ", firstGrapheme("  ñandú"))
        assertEquals("👩‍👩‍👧", firstGrapheme("👩‍👩‍👧 family"))
        assertNull(firstGrapheme("   "))
        assertNull(firstGrapheme(null))
    }
}
