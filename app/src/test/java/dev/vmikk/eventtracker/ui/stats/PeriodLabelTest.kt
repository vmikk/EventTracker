package dev.vmikk.eventtracker.ui.stats

import dev.vmikk.eventtracker.domain.stats.PeriodKind
import dev.vmikk.eventtracker.domain.stats.StatsPeriod
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodLabelTest {
    private val day = LocalDate.of(2026, 12, 17)
    private val range = "%1\$s – %2\$s"

    @Test fun `labels per kind`() {
        val us = Locale.US
        assertEquals(
            "December 2026",
            formatPeriodLabel(StatsPeriod.containing(PeriodKind.MONTH, day, DayOfWeek.MONDAY), us, range),
        )
        assertEquals(
            "2026",
            formatPeriodLabel(StatsPeriod.containing(PeriodKind.YEAR, day, DayOfWeek.MONDAY), us, range),
        )
        assertEquals(
            "Dec 14, 2026 – Dec 20, 2026",
            formatPeriodLabel(StatsPeriod.containing(PeriodKind.WEEK, day, DayOfWeek.MONDAY), us, range),
        )
        assertEquals("Dec 17, 2026", formatPeriodLabel(StatsPeriod(PeriodKind.CUSTOM, day, day), us, range))
        assertEquals(
            "Detsember 2026",
            formatPeriodLabel(
                StatsPeriod.containing(PeriodKind.MONTH, day, DayOfWeek.MONDAY),
                Locale.forLanguageTag("et"),
                range,
            ),
        )
    }
}
