package dev.vmikk.eventtracker.domain.stats

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsPeriodTest {
    private val day = LocalDate.of(2026, 12, 17) // Thursday

    @Test fun `week respects week start`() {
        val monday = StatsPeriod.containing(PeriodKind.WEEK, day, DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2026, 12, 14), monday.start)
        assertEquals(LocalDate.of(2026, 12, 20), monday.end)
        val sunday = StatsPeriod.containing(PeriodKind.WEEK, day, DayOfWeek.SUNDAY)
        assertEquals(LocalDate.of(2026, 12, 13), sunday.start)
        assertEquals(7, sunday.dayCount)
    }

    @Test fun `month and year bounds and shifting`() {
        val month = StatsPeriod.containing(PeriodKind.MONTH, day, DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2026, 12, 1), month.start)
        assertEquals(LocalDate.of(2026, 12, 31), month.end)
        val feb = month.shifted(2, DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2027, 2, 1), feb.start)
        assertEquals(LocalDate.of(2027, 2, 28), feb.end)
        val year = StatsPeriod.containing(PeriodKind.YEAR, day, DayOfWeek.MONDAY).shifted(-1, DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2025, 1, 1), year.start)
        assertEquals(365, year.dayCount)
        val week = StatsPeriod.containing(PeriodKind.WEEK, day, DayOfWeek.MONDAY).shifted(-1, DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2026, 12, 7), week.start)
    }

    @Test fun `custom shifts by its length and picks bucket size`() {
        val custom = StatsPeriod(PeriodKind.CUSTOM, day, day.plusDays(9))
        val next = custom.shifted(1, DayOfWeek.MONDAY)
        assertEquals(day.plusDays(10), next.start)
        assertEquals(day.plusDays(19), next.end)
        assertEquals(BucketSize.DAY, custom.bucketSize)
        assertEquals(BucketSize.WEEK, StatsPeriod(PeriodKind.CUSTOM, day, day.plusDays(31)).bucketSize)
        assertEquals(BucketSize.WEEK, StatsPeriod(PeriodKind.CUSTOM, day, day.plusDays(181)).bucketSize)
        assertEquals(BucketSize.MONTH, StatsPeriod(PeriodKind.CUSTOM, day, day.plusDays(182)).bucketSize)
        assertEquals(BucketSize.MONTH, StatsPeriod.containing(PeriodKind.YEAR, day, DayOfWeek.MONDAY).bucketSize)
    }

    @Test fun `contains works for dates and epoch days`() {
        val month = StatsPeriod.containing(PeriodKind.MONTH, day, DayOfWeek.MONDAY)
        assertTrue(day in month)
        assertTrue(day.toEpochDay() in month)
        assertFalse(LocalDate.of(2027, 1, 1) in month)
    }
}
