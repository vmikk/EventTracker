package dev.vmikk.eventtracker.ui.stats

import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.stats.CustomFrequency
import dev.vmikk.eventtracker.domain.stats.HeatDay
import dev.vmikk.eventtracker.domain.stats.StatsPeriod
import dev.vmikk.eventtracker.domain.stats.TypeStats
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Stats overview.
 * @property period the shown period; null only while loading.
 * @property canGoNext false when the next period starts after today (no future periods).
 * @property cards one per non-archived type in user order, then archived types that have entries in the period
 *   (their [TypeStatsCardUi.type] has `archived = true`).
 * @property customFrequencies custom entries of the period, most frequent first.
 */
data class StatsUiState(
    val isLoading: Boolean = true,
    val today: LocalDate? = null,
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val period: StatsPeriod? = null,
    val canGoNext: Boolean = false,
    val cards: List<TypeStatsCardUi> = emptyList(),
    val customFrequencies: List<CustomFrequency> = emptyList(),
)

/** An event type with its computed stats. */
data class TypeStatsCardUi(val type: EventType, val stats: TypeStats)

/**
 * Detail stats of one type.
 * @property notFound the type was deleted; the screen navigates back.
 * @property heatmapYear year shown by [heatmap] (independent of [period]); [canGoNextYear] false for the current year.
 */
data class TypeStatsUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val today: LocalDate? = null,
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val type: EventType? = null,
    val period: StatsPeriod? = null,
    val canGoNext: Boolean = false,
    val stats: TypeStats? = null,
    val heatmapYear: Int = 0,
    val canGoNextYear: Boolean = false,
    val heatmap: List<HeatDay> = emptyList(),
)
