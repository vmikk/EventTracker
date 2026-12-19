package dev.vmikk.eventtracker.ui.stats

import dev.vmikk.eventtracker.domain.stats.SeriesBucket
import dev.vmikk.eventtracker.ui.stats.charts.BarLevels
import dev.vmikk.eventtracker.ui.stats.charts.barLevels
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class BarLevelsTest {
    @Test fun `levels are fractions of the bucket length`() {
        val start = LocalDate.of(2026, 12, 1)
        assertEquals(BarLevels(1f, 1f), barLevels(SeriesBucket(start, start, 1, 1)))
        assertEquals(BarLevels(0f, 0f), barLevels(SeriesBucket(start, start, 0, 0)))
        val week = barLevels(SeriesBucket(start, start.plusDays(3), happened = 1, applicableDays = 2))
        assertEquals(0.5f, week.applicable)
        assertEquals(0.25f, week.happened)
    }
}
