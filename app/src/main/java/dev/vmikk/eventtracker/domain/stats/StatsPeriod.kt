package dev.vmikk.eventtracker.domain.stats

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Kind of period that a stats view covers. */
enum class PeriodKind { WEEK, MONTH, YEAR, CUSTOM }

/** Granularity of the bars of a period's series chart. */
enum class BucketSize { DAY, WEEK, MONTH }

/**
 * An inclusive date range [start]..[end] of a [kind]. WEEK starts on the user's week start, MONTH/YEAR are calendar
 * months/years, CUSTOM is any range (start ≤ end).
 */
data class StatsPeriod(val kind: PeriodKind, val start: LocalDate, val end: LocalDate) {
    init {
        require(!end.isBefore(start)) { "end $end before start $start" }
    }

    val dayCount: Int get() = (ChronoUnit.DAYS.between(start, end) + 1).toInt()

    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)

    operator fun contains(epochDay: Long): Boolean = epochDay in start.toEpochDay()..end.toEpochDay()

    /** The period [steps] periods later (negative = earlier). CUSTOM moves by its own length. */
    fun shifted(steps: Int, weekStart: DayOfWeek): StatsPeriod = when (kind) {
        PeriodKind.WEEK -> containing(kind, start.plusWeeks(steps.toLong()), weekStart)

        PeriodKind.MONTH -> containing(kind, start.plusMonths(steps.toLong()), weekStart)

        PeriodKind.YEAR -> containing(kind, start.plusYears(steps.toLong()), weekStart)

        PeriodKind.CUSTOM -> {
            val offset = dayCount.toLong() * steps
            StatsPeriod(kind, start.plusDays(offset), end.plusDays(offset))
        }
    }

    /** Bar granularity: days for WEEK/MONTH, months for YEAR; CUSTOM ≤ 31 days → days, ≤ 26 weeks → weeks, else months. */
    val bucketSize: BucketSize
        get() = when (kind) {
            PeriodKind.WEEK, PeriodKind.MONTH -> BucketSize.DAY

            PeriodKind.YEAR -> BucketSize.MONTH

            PeriodKind.CUSTOM -> when {
                dayCount <= MAX_DAY_BUCKETS -> BucketSize.DAY
                dayCount <= MAX_WEEK_BUCKETS * DAYS_PER_WEEK -> BucketSize.WEEK
                else -> BucketSize.MONTH
            }
        }

    companion object {
        private const val MAX_DAY_BUCKETS = 31
        private const val MAX_WEEK_BUCKETS = 26
        private const val DAYS_PER_WEEK = 7

        /** The WEEK/MONTH/YEAR period containing [date]. For CUSTOM returns the single day [date]. */
        fun containing(kind: PeriodKind, date: LocalDate, weekStart: DayOfWeek): StatsPeriod = when (kind) {
            PeriodKind.WEEK -> {
                val start = date.with(TemporalAdjusters.previousOrSame(weekStart))
                StatsPeriod(kind, start, start.plusDays(DAYS_PER_WEEK - 1L))
            }

            PeriodKind.MONTH -> StatsPeriod(kind, date.withDayOfMonth(1), date.with(TemporalAdjusters.lastDayOfMonth()))

            PeriodKind.YEAR -> StatsPeriod(kind, date.withDayOfYear(1), date.with(TemporalAdjusters.lastDayOfYear()))

            PeriodKind.CUSTOM -> StatsPeriod(kind, date, date)
        }
    }
}
