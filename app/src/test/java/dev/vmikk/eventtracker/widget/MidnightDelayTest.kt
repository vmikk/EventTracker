package dev.vmikk.eventtracker.widget

import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class MidnightDelayTest {
    private val tallinn = ZoneId.of("Europe/Tallinn")

    private fun at(text: String) = ZonedDateTime.parse(text).withZoneSameInstant(tallinn)

    @Test
    fun `normal day is time to midnight plus one minute`() {
        // 22:00 -> 00:00 is 2 h
        assertEquals(Duration.ofHours(2).plusMinutes(1), delayUntilNextMidnight(at("2026-12-20T20:00:00Z")))
    }

    @Test
    fun `grace is configurable`() {
        assertEquals(
            Duration.ofHours(2).plusSeconds(1),
            delayUntilNextMidnight(at("2026-12-20T20:00:00Z"), Duration.ofSeconds(1)),
        )
    }

    @Test
    fun `spring forward day is 23 hours long`() {
        // Tallinn 2026-03-29 03:00 -> 04:00. Start of that day: 00:00 EET = 22:00Z on the 28th.
        val start = ZonedDateTime.of(2026, 3, 29, 0, 0, 0, 0, tallinn)
        assertEquals(Duration.ofHours(23).plusMinutes(1), delayUntilNextMidnight(start))
    }

    @Test
    fun `fall back day is 25 hours long`() {
        // Tallinn 2026-10-25 04:00 -> 03:00.
        val start = ZonedDateTime.of(2026, 10, 25, 0, 0, 0, 0, tallinn)
        assertEquals(Duration.ofHours(25).plusMinutes(1), delayUntilNextMidnight(start))
    }

    @Test
    fun `just before midnight before a DST day`() {
        val now = ZonedDateTime.of(2026, 3, 28, 23, 30, 0, 0, tallinn)
        assertEquals(Duration.ofMinutes(31), delayUntilNextMidnight(now))
    }
}
