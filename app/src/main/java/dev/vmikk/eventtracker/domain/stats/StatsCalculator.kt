package dev.vmikk.eventtracker.domain.stats

import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyValue
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/*
 * Pure statistics functions (no Android, no I/O). Inputs are domain objects; callers pass ALL entries of a type
 * (any date) where streaks or first-tracked dates are needed. Definitions are in the KDoc of the result models.
 *
 * Interpretation notes:
 *  - Several entries for the same day (which storage prevents) are collapsed to the one with the latest `updatedAt`
 *    for day counting, property stats and the heatmap; streaks only look at distinct days.
 *  - A Choice value with no selected option counts as "no value".
 *  - `applicableDays` of a type is computed from the type's `createdAt` and earliest entry; the entries passed to
 *    [buildSeries] are assumed to belong to one type already.
 */

private const val DAYS_PER_WEEK = 7L

/**
 * Full stats of [type] for [period]. [entries] = all entries of this type (any date, any order; entries of other types
 * are ignored). [zone] converts `type.createdAt` (epoch millis) to a date.
 */
fun computeTypeStats(
    type: EventType,
    entries: List<DayEntry>,
    period: StatsPeriod,
    today: LocalDate,
    zone: ZoneId,
): TypeStats {
    val mine = entries.filter { it.eventTypeId == type.id }
    val firstTracked = firstTrackedDate(type, mine, zone)
    val lo = maxOf(period.start, firstTracked)
    val hi = minOf(period.end, today)
    val applicable = if (lo.isAfter(hi)) 0 else (hi.toEpochDay() - lo.toEpochDay() + 1).toInt()

    val inRange = if (applicable == 0) {
        emptyList()
    } else {
        latestPerDay(mine).filter { it.epochDay in lo.toEpochDay()..hi.toEpochDay() }
    }
    val happened = inRange.filter { it.state == EntryState.HAPPENED }
    val notHappened = inRange.count { it.state == EntryState.NOT_HAPPENED }
    val (current, best) = computeStreaks(mine.filter { it.state == EntryState.HAPPENED }.map { it.epochDay }, today)

    val weekdays = DayOfWeek.entries.associateWith { 0 }.toMutableMap()
    happened.forEach { e ->
        val dow = LocalDate.ofEpochDay(e.epochDay).dayOfWeek
        weekdays[dow] = weekdays.getValue(dow) + 1
    }

    return TypeStats(
        typeId = type.id,
        applicableDays = applicable,
        happenedDays = happened.size,
        notHappenedDays = notHappened,
        unsetDays = applicable - happened.size - notHappened,
        happenedRatio = if (applicable == 0) 0.0 else happened.size.toDouble() / applicable,
        totalCount = happened.sumOf { it.count },
        currentStreak = current,
        bestStreak = best,
        properties = type.properties.sortedBy { it.sortOrder }.mapNotNull { computePropertyStats(it, happened) },
        series = buildSeries(mine, period, today, firstTracked),
        weekdays = weekdays,
    )
}

private fun firstTrackedDate(type: EventType, entries: List<DayEntry>, zone: ZoneId): LocalDate {
    val created = Instant.ofEpochMilli(type.createdAt).atZone(zone).toLocalDate()
    val earliest = entries.minOfOrNull { it.epochDay } ?: return created
    return minOf(created, LocalDate.ofEpochDay(earliest))
}

private fun latestPerDay(entries: List<DayEntry>): List<DayEntry> =
    entries.groupBy { it.epochDay }.values.map { sameDay -> sameDay.maxBy { it.updatedAt } }

/**
 * (current, best) streak from the epoch days with a HAPPENED entry, as defined on [TypeStats]. Days after [today] are
 * ignored and duplicates are tolerated.
 */
fun computeStreaks(happenedDays: Collection<Long>, today: LocalDate): Pair<Int, Int> {
    val todayEpoch = today.toEpochDay()
    val days = happenedDays.filter { it <= todayEpoch }.toSortedSet()
    if (days.isEmpty()) return 0 to 0

    var best = 0
    var run = 0
    var previous: Long? = null
    for (d in days) {
        run = if (previous != null && d == previous + 1) run + 1 else 1
        best = maxOf(best, run)
        previous = d
    }

    var cursor = if (todayEpoch in days) todayEpoch else todayEpoch - 1
    var current = 0
    while (cursor in days) {
        current++
        cursor--
    }
    return current to best
}

/**
 * Stats of one property over [happenedEntries] (HAPPENED entries of its type), or null when none has a value.
 * Values whose type does not match the property kind are ignored; unknown option ids are ignored.
 */
fun computePropertyStats(property: EventProperty, happenedEntries: List<DayEntry>): PropertyStats? {
    val values = happenedEntries.mapNotNull { it.values[property.id] }
    return when (property.kind) {
        PropertyKind.NUMBER -> numeric(property, values.filterIsInstance<PropertyValue.Number>().map { it.value })

        PropertyKind.DURATION ->
            numeric(property, values.filterIsInstance<PropertyValue.Duration>().map { it.minutes.toDouble() })

        PropertyKind.BOOLEAN -> {
            val bools = values.filterIsInstance<PropertyValue.Bool>()
            if (bools.isEmpty()) {
                null
            } else {
                val yes = bools.count { it.value }
                PropertyStats.Bool(property, bools.size, yes, bools.size - yes)
            }
        }

        PropertyKind.SINGLE_CHOICE, PropertyKind.MULTI_CHOICE -> choice(property, values)

        PropertyKind.TEXT -> {
            val count = values.count { it is PropertyValue.Text }
            if (count == 0) null else PropertyStats.Text(property, count)
        }
    }
}

private fun numeric(property: EventProperty, numbers: List<Double>): PropertyStats? {
    if (numbers.isEmpty()) return null
    val sum = numbers.sum()
    return PropertyStats.Numeric(property, numbers.size, sum, sum / numbers.size, numbers.min(), numbers.max())
}

private fun choice(property: EventProperty, values: List<PropertyValue>): PropertyStats? {
    val selections = values.filterIsInstance<PropertyValue.Choice>().filter { it.optionIds.isNotEmpty() }
    if (selections.isEmpty()) return null
    val counts = HashMap<String, Int>()
    selections.forEach { s -> s.optionIds.forEach { counts.merge(it, 1, Int::plus) } }
    val options = property.options
        .sortedBy { it.sortOrder }
        .map { it to (counts[it.id] ?: 0) }
        .filter { (option, count) -> !option.archived || count > 0 }
    return PropertyStats.Choice(property, selections.size, options)
}

/**
 * Buckets covering [period] at its [StatsPeriod.bucketSize]: DAY = each day, WEEK = 7-day chunks from the period start
 * (the last may be shorter), MONTH = calendar months clamped to the period. [firstTracked] as for applicable days.
 */
fun buildSeries(
    entries: List<DayEntry>,
    period: StatsPeriod,
    today: LocalDate,
    firstTracked: LocalDate,
): List<SeriesBucket> {
    val happenedDays = entries.filter { it.state == EntryState.HAPPENED }.map { it.epochDay }.distinct().sorted()
    val lo = firstTracked.toEpochDay()
    val hi = today.toEpochDay()

    fun bucket(start: LocalDate, end: LocalDate): SeriesBucket {
        val from = maxOf(start.toEpochDay(), lo)
        val to = minOf(end.toEpochDay(), hi)
        val applicable = if (from > to) 0 else (to - from + 1).toInt()
        val happened = if (from > to) 0 else lowerBound(happenedDays, to + 1) - lowerBound(happenedDays, from)
        return SeriesBucket(start, end, happened, applicable)
    }

    val result = ArrayList<SeriesBucket>()
    var start = period.start
    while (!start.isAfter(period.end)) {
        val naturalEnd = when (period.bucketSize) {
            BucketSize.DAY -> start
            BucketSize.WEEK -> start.plusDays(DAYS_PER_WEEK - 1)
            BucketSize.MONTH -> start.with(TemporalAdjusters.lastDayOfMonth())
        }
        val end = minOf(naturalEnd, period.end)
        result += bucket(start, end)
        start = end.plusDays(1)
    }
    return result
}

/** Index of the first element of the sorted [list] that is >= [key] (list size when none). */
private fun lowerBound(list: List<Long>, key: Long): Int {
    var low = 0
    var high = list.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (list[mid] < key) low = mid + 1 else high = mid
    }
    return low
}

/** One [HeatDay] per day of [year] (Jan 1 .. Dec 31) for the entries of one type. */
fun yearHeatmap(entries: List<DayEntry>, year: Int, today: LocalDate): List<HeatDay> {
    val byDay = latestPerDay(entries).associateBy { it.epochDay }
    val first = LocalDate.of(year, 1, 1)
    return (0 until first.lengthOfYear()).map { offset ->
        val date = first.plusDays(offset.toLong())
        val entry = byDay[date.toEpochDay()]
        HeatDay(
            date = date,
            state = entry?.state,
            count = if (entry?.state == EntryState.HAPPENED) entry.count else 0,
            future = date.isAfter(today),
        )
    }
}

/**
 * Custom entries of [period] grouped by `textNorm`, most frequent first (ties: most recent first, then text).
 * [CustomFrequency.days] counts distinct days; [CustomFrequency.text] is the spelling of the most recently created
 * entry of the group.
 */
fun customFrequencies(entries: List<CustomEntry>, period: StatsPeriod): List<CustomFrequency> {
    return entries.filter { it.epochDay in period }
        .groupBy { it.textNorm }
        .map { (norm, group) ->
            val latest = group.maxBy { it.createdAt }
            FrequencyRow(
                CustomFrequency(
                    norm,
                    latest.text,
                    group.map {
                        it.epochDay
                    }.distinct().size,
                ),
                latest.createdAt,
            )
        }
        .sortedWith(
            compareByDescending<FrequencyRow> { it.frequency.days }
                .thenByDescending { it.latestCreatedAt }
                .thenBy { it.frequency.text },
        )
        .map { it.frequency }
}

private class FrequencyRow(val frequency: CustomFrequency, val latestCreatedAt: Long)
