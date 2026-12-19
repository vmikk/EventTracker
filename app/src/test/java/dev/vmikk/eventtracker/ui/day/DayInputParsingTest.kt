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
