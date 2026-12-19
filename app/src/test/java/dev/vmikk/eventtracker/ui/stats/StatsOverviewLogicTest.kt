package dev.vmikk.eventtracker.ui.stats

import dev.vmikk.eventtracker.domain.stats.CustomFrequency
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsOverviewLogicTest {
    private val frequencies = List(14) { CustomFrequency("t$it", "T$it", 1) }

    @Test
    fun `custom frequencies are collapsed to ten`() {
        assertEquals(COLLAPSED_CUSTOM_COUNT, visibleCustomFrequencies(frequencies, showAll = false).size)
        assertEquals(14, visibleCustomFrequencies(frequencies, showAll = true).size)
        assertEquals(3, visibleCustomFrequencies(frequencies.take(3), showAll = false).size)
    }

    @Test
    fun `swipe direction and threshold`() {
        assertEquals(SwipeAction.PREVIOUS, swipeAction(200f))
        assertEquals(SwipeAction.NEXT, swipeAction(-200f))
        assertNull(swipeAction(50f))
        assertNull(swipeAction(-50f))
        assertEquals(SwipeAction.NEXT, swipeAction(-SWIPE_THRESHOLD_PX))
    }

    @Test
    fun `picker millis round trip`() {
        val date = LocalDate.of(2026, 12, 17)
        assertEquals(date, pickerMillisToDate(date.toPickerMillis()))
    }

    @Test
    fun `picked range`() {
        val a = LocalDate.of(2026, 12, 3)
        val b = LocalDate.of(2026, 12, 9)
        assertNull(pickedRange(null, null))
        assertEquals(a to a, pickedRange(a.toPickerMillis(), null))
        assertEquals(a to b, pickedRange(a.toPickerMillis(), b.toPickerMillis()))
    }

    @Test
    fun `dates after today are not selectable`() {
        val today = LocalDate.of(2026, 12, 17)
        val selectable = UpToDate(today)
        assertTrue(selectable.isSelectableDate(today.toPickerMillis()))
        assertFalse(selectable.isSelectableDate(today.plusDays(1).toPickerMillis()))
        assertTrue(selectable.isSelectableYear(2026))
        assertFalse(selectable.isSelectableYear(2027))
    }
}
