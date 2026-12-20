package dev.vmikk.eventtracker.work.reminder

import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NextReminderAtTest {
    private val tallinn = ZoneId.of("Europe/Tallinn")

    private fun at(text: String) = ZonedDateTime.parse(text)

    @Test
    fun `later today stays today`() {
        val next = nextReminderAt(at("2026-12-20T10:00:00+02:00[Europe/Tallinn]"), LocalTime.of(21, 0))
        assertEquals(at("2026-12-20T21:00:00+02:00[Europe/Tallinn]"), next)
    }

    @Test
    fun `earlier time goes to tomorrow`() {
        val next = nextReminderAt(at("2026-12-20T10:00:00+02:00[Europe/Tallinn]"), LocalTime.of(8, 0))
        assertEquals(at("2026-12-21T08:00:00+02:00[Europe/Tallinn]"), next)
    }

    @Test
    fun `exactly now goes to tomorrow`() {
        val now = at("2026-12-20T10:00:00+02:00[Europe/Tallinn]")
        assertEquals(now.plusDays(1), nextReminderAt(now, LocalTime.of(10, 0)))
    }

    @Test
    fun `spring forward gap resolves to a valid later time`() {
        // 2026-03-29: 03:00 -> 04:00 in Tallinn, so 03:30 does not exist.
        val now = ZonedDateTime.of(2026, 3, 29, 1, 0, 0, 0, tallinn)
        val next = nextReminderAt(now, LocalTime.of(3, 30))
        assertEquals(LocalTime.of(4, 30), next.toLocalTime())
        assertEquals(now.toLocalDate(), next.toLocalDate())
        assertTrue(next.isAfter(now))
    }

    @Test
    fun `day before spring forward lands on the gap day`() {
        val now = ZonedDateTime.of(2026, 3, 28, 23, 0, 0, 0, tallinn)
        val next = nextReminderAt(now, LocalTime.of(3, 30))
        assertEquals(LocalTime.of(4, 30), next.toLocalTime())
        assertEquals(now.toLocalDate().plusDays(1), next.toLocalDate())
    }

    @Test
    fun `fall back overlap keeps the offset of now`() {
        // 2026-10-25: 04:00 -> 03:00 in Tallinn, so 03:30 occurs twice.
        val first = ZonedDateTime.of(2026, 10, 25, 2, 0, 0, 0, tallinn).plusHours(1) // 03:00 summer time
        val next = nextReminderAt(first, LocalTime.of(3, 30))
        assertEquals(first.offset, next.offset)
        assertEquals(LocalTime.of(3, 30), next.toLocalTime())
        assertTrue(next.isAfter(first))
    }

    @Test
    fun `fall back second pass of the hour goes to tomorrow`() {
        val second = ZonedDateTime.of(2026, 10, 25, 3, 40, 0, 0, tallinn).withLaterOffsetAtOverlap()
        val next = nextReminderAt(second, LocalTime.of(3, 30))
        assertEquals(second.toLocalDate().plusDays(1), next.toLocalDate())
    }
}
