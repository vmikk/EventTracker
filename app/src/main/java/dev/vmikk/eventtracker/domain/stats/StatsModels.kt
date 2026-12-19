package dev.vmikk.eventtracker.domain.stats

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.PropertyOption
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Statistics of one event type over a [StatsPeriod]. See `StatsCalculator.kt` for exact definitions.
 *
 * @property applicableDays days of the period that count: not after `today`, and not before the type was tracked
 *   (the earlier of its creation date and its first entry). 0 when the whole period is outside.
 * @property happenedDays / [notHappenedDays] entries in those days by state; [unsetDays] = the rest.
 * @property happenedRatio happened / applicable (0.0 when applicable is 0).
 * @property totalCount sum of `count` over HAPPENED entries ("3 coffees" counts 3).
 * @property currentStreak consecutive HAPPENED days ending today — or ending yesterday when today has no HAPPENED
 *   entry yet (an unfinished day doesn't break a streak). Period-independent.
 * @property bestStreak longest run of consecutive HAPPENED days over all history. Period-independent.
 * @property properties stats per property that has at least one value in the period, in property order
 *   (archived properties included when they have values).
 * @property series one bucket per [StatsPeriod.bucketSize] step covering the whole period.
 * @property weekdays HAPPENED days in the period per day of week (all 7 keys present).
 */
data class TypeStats(
    val typeId: String,
    val applicableDays: Int,
    val happenedDays: Int,
    val notHappenedDays: Int,
    val unsetDays: Int,
    val happenedRatio: Double,
    val totalCount: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val properties: List<PropertyStats>,
    val series: List<SeriesBucket>,
    val weekdays: Map<DayOfWeek, Int>,
)

/** Aggregates of one property over the HAPPENED entries of a period that have a value for it. */
sealed interface PropertyStats {
    val property: EventProperty

    /** Entries with a value. */
    val valueCount: Int

    /** NUMBER and DURATION (minutes). */
    data class Numeric(
        override val property: EventProperty,
        override val valueCount: Int,
        val sum: Double,
        val average: Double,
        val min: Double,
        val max: Double,
    ) : PropertyStats

    data class Bool(override val property: EventProperty, override val valueCount: Int, val yes: Int, val no: Int) :
        PropertyStats

    /**
     * SINGLE_CHOICE / MULTI_CHOICE. [options] = every option of the property (archived ones only if used), in option
     * order, with the number of entries selecting it. For MULTI_CHOICE counts may sum to more than [valueCount].
     */
    data class Choice(
        override val property: EventProperty,
        override val valueCount: Int,
        val options: List<Pair<PropertyOption, Int>>,
    ) : PropertyStats

    /** TEXT: only how often it was filled in. */
    data class Text(override val property: EventProperty, override val valueCount: Int) : PropertyStats
}

/**
 * One bar of the series chart: [start]..[end] inclusive (clamped to the period), [happened] HAPPENED days in it,
 * [applicableDays] as in [TypeStats.applicableDays] restricted to the bucket.
 */
data class SeriesBucket(val start: LocalDate, val end: LocalDate, val happened: Int, val applicableDays: Int)

/** One day of a year heatmap. [state] null = unset; [future] days after today. [count] the entry's count if HAPPENED. */
data class HeatDay(val date: LocalDate, val state: EntryState?, val count: Int, val future: Boolean)

/** A custom-entry text and on how many days of the period it occurred. [text] = the most recent spelling. */
data class CustomFrequency(val textNorm: String, val text: String, val days: Int)
