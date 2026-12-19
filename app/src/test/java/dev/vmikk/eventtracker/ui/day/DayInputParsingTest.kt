package dev.vmikk.eventtracker.ui.day

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayInputParsingTest {
    @Test
    fun `parses dot and comma decimals`() {
        assertEquals(5.5, parseDecimal("5.5")!!, 0.0)
        assertEquals(5.5, parseDecimal(" 5,5 ")!!, 0.0)
        assertEquals(30.0, parseDecimal("30")!!, 0.0)
    }

    @Test
    fun `rejects blank malformed negative and non finite`() {
        assertNull(parseDecimal(""))
        assertNull(parseDecimal("  "))
        assertNull(parseDecimal("abc"))
        assertNull(parseDecimal("-1"))
        assertNull(parseDecimal("NaN"))
        assertNull(parseDecimal("Infinity"))
    }

    @Test
    fun `valid input allows blank`() {
        assertTrue(isValidDecimalInput(""))
        assertTrue(isValidDecimalInput("2,5"))
        assertFalse(isValidDecimalInput("2x"))
    }

    @Test
    fun `formats numbers without grouping and with at most two decimals`() {
        assertEquals("5", formatNumber(5.0, Locale.US))
        assertEquals("5.5", formatNumber(5.5, Locale.US))
        assertEquals("0.25", formatNumber(0.254, Locale.US))
        assertEquals("1500", formatNumber(1500.0, Locale.US))
        assertEquals("5,5", formatNumber(5.5, Locale.GERMANY))
    }

    @Test
    fun `formats values for input`() {
        assertEquals("", formatForInput(null))
        assertEquals("5", formatForInput(5.0))
        assertEquals("5.5", formatForInput(5.5))
        assertEquals("0.25", formatForInput(0.25))
    }
}

class DurationParsingTest {
    @Test
    fun `parses minutes clock and word forms`() {
        assertEquals(90, parseDurationMinutes("90"))
        assertEquals(90, parseDurationMinutes(" 1:30 "))
        assertEquals(90, parseDurationMinutes("1h 30m"))
        assertEquals(90, parseDurationMinutes("1h30m"))
        assertEquals(60, parseDurationMinutes("1h"))
        assertEquals(45, parseDurationMinutes("45m"))
        assertEquals(90, parseDurationMinutes("1 hour 30 minutes"))
        assertEquals(0, parseDurationMinutes("0"))
    }

    @Test
    fun `rejects blank malformed and negative`() {
        assertNull(parseDurationMinutes(""))
        assertNull(parseDurationMinutes("abc"))
        assertNull(parseDurationMinutes("-5"))
        assertNull(parseDurationMinutes("1:75"))
        assertNull(parseDurationMinutes("1.5"))
        assertNull(parseDurationMinutes("h"))
    }

    @Test
    fun `input format round trips`() {
        assertEquals("", formatDurationForInput(null))
        assertEquals("45", formatDurationForInput(45))
        assertEquals("1:30", formatDurationForInput(90))
        assertEquals("2:05", formatDurationForInput(125))
        listOf(0, 5, 59, 60, 90, 125, 600).forEach {
            assertEquals(it, parseDurationMinutes(formatDurationForInput(it)))
        }
    }
}
