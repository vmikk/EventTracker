package dev.vmikk.eventtracker.domain.stats

import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyOption
import dev.vmikk.eventtracker.domain.model.PropertyValue
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsCalculatorTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 3, 15)

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    private fun millis(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli()

    private fun type(created: LocalDate = d(2026, 1, 1), properties: List<EventProperty> = emptyList()) =
        EventType("t", "Run", null, 0, null, 0, false, millis(created), 0L, properties)

    private fun entry(
        date: LocalDate,
        state: EntryState = EntryState.HAPPENED,
        count: Int = 1,
        values: Map<String, PropertyValue> = emptyMap(),
        typeId: String = "t",
        updatedAt: Long = 0L,
    ) = DayEntry(date.toEpochDay(), typeId, state, count, values, null, updatedAt)

    private fun period(kind: PeriodKind, start: LocalDate, end: LocalDate) = StatsPeriod(kind, start, end)

    private val march = period(PeriodKind.MONTH, d(2026, 3, 1), d(2026, 3, 31))

    private fun prop(kind: PropertyKind, options: List<PropertyOption> = emptyList(), sortOrder: Int = 0) =
        EventProperty("p$sortOrder", "t", "P", kind, null, options, sortOrder)

    // ---- computeTypeStats

    @Test
    fun typeStats_basicCounts() {
        val entries = listOf(
            entry(d(2026, 3, 1), count = 3),
            entry(d(2026, 3, 2)),
            entry(d(2026, 3, 3), EntryState.NOT_HAPPENED),
            entry(d(2026, 3, 20)), // future, ignored
            entry(d(2026, 3, 5), typeId = "other"),
        )
        val s = computeTypeStats(type(), entries, march, today, zone)
        assertEquals("t", s.typeId)
        assertEquals(15, s.applicableDays)
        assertEquals(2, s.happenedDays)
        assertEquals(1, s.notHappenedDays)
        assertEquals(12, s.unsetDays)
        assertEquals(2.0 / 15, s.happenedRatio, 1e-9)
        assertEquals(4, s.totalCount)
        assertEquals(7, s.weekdays.size)
        assertEquals(1, s.weekdays[DayOfWeek.SUNDAY]) // 2026-03-01 is a Sunday
        assertEquals(1, s.weekdays[DayOfWeek.MONDAY])
        assertEquals(0, s.weekdays[DayOfWeek.FRIDAY])
        assertEquals(31, s.series.size)
    }

    @Test
    fun typeStats_periodInFuture() {
        val p = period(PeriodKind.MONTH, d(2026, 4, 1), d(2026, 4, 30))
        val s = computeTypeStats(type(), listOf(entry(d(2026, 4, 2))), p, today, zone)
        assertEquals(0, s.applicableDays)
        assertEquals(0, s.happenedDays)
        assertEquals(0, s.unsetDays)
        assertEquals(0, s.totalCount)
        assertEquals(0.0, s.happenedRatio, 0.0)
        assertTrue(s.series.all { it.applicableDays == 0 && it.happened == 0 })
    }

    @Test
    fun typeStats_createdMidPeriod() {
        val s = computeTypeStats(type(created = d(2026, 3, 10)), emptyList(), march, today, zone)
        assertEquals(6, s.applicableDays) // 10..15
        assertEquals(6, s.unsetDays)
    }

    @Test
    fun typeStats_backfilledBeforeCreatedAt() {
        val s = computeTypeStats(
            type(created = d(2026, 3, 10)),
            listOf(entry(d(2026, 3, 5)), entry(d(2026, 3, 12))),
            march,
            today,
            zone,
        )
        assertEquals(11, s.applicableDays) // 5..15
        assertEquals(2, s.happenedDays)
        assertEquals(9, s.unsetDays)
    }

    @Test
    fun typeStats_createdAfterToday_withNoEntries() {
        val s = computeTypeStats(type(created = d(2026, 4, 1)), emptyList(), march, today, zone)
        assertEquals(0, s.applicableDays)
    }

    @Test
    fun typeStats_streaksAreIndependentOfPeriod() {
        val entries = (11..15).map { entry(d(2026, 3, it)) }
        val p = period(PeriodKind.MONTH, d(2026, 2, 1), d(2026, 2, 28))
        val s = computeTypeStats(type(), entries, p, today, zone)
        assertEquals(5, s.currentStreak)
        assertEquals(5, s.bestStreak)
        assertEquals(0, s.happenedDays)
    }

    @Test
    fun typeStats_propertiesInSortOrderIncludingArchived_nullsDropped() {
        val a = prop(PropertyKind.NUMBER, sortOrder = 2)
        val b = prop(PropertyKind.BOOLEAN, sortOrder = 1).copy(archived = true)
        val c = prop(PropertyKind.TEXT, sortOrder = 3)
        val entries = listOf(
            entry(d(2026, 3, 1), values = mapOf("p2" to PropertyValue.Number(5.0), "p1" to PropertyValue.Bool(true))),
            entry(d(2026, 3, 2), EntryState.NOT_HAPPENED, values = mapOf("p3" to PropertyValue.Text("x"))),
            entry(d(2026, 2, 1), values = mapOf("p3" to PropertyValue.Text("outside"))),
        )
        val s = computeTypeStats(type(properties = listOf(a, b, c)), entries, march, today, zone)
        assertEquals(listOf("p1", "p2"), s.properties.map { it.property.id })
    }

    @Test
    fun typeStats_duplicateSameDayUsesLatestUpdate() {
        val entries = listOf(
            entry(d(2026, 3, 1), EntryState.NOT_HAPPENED, updatedAt = 1),
            entry(d(2026, 3, 1), EntryState.HAPPENED, updatedAt = 2),
        )
        val s = computeTypeStats(type(), entries, march, today, zone)
        assertEquals(1, s.happenedDays)
        assertEquals(0, s.notHappenedDays)
    }

    @Test
    fun typeStats_manyEntriesIsFast() {
        val start = d(2000, 1, 1)
        val entries = (0 until 10_000).map { entry(start.plusDays(it.toLong())) }
        val p = period(PeriodKind.YEAR, d(2020, 1, 1), d(2020, 12, 31))
        val s = computeTypeStats(type(created = start), entries, p, d(2026, 1, 1), zone)
        assertEquals(366, s.happenedDays)
        assertEquals(12, s.series.size)
    }

    // ---- computeStreaks

    @Test
    fun streaks_empty() {
        assertEquals(0 to 0, computeStreaks(emptyList(), today))
    }

    @Test
    fun streaks_todayHappened() {
        val days = listOf(13L, 14L, 15L).map { d(2026, 3, it.toInt()).toEpochDay() }
        assertEquals(3 to 3, computeStreaks(days, today))
    }

    @Test
    fun streaks_todayUnsetKeepsRunEndingYesterday() {
        val days = listOf(12, 13, 14).map { d(2026, 3, it).toEpochDay() }
        assertEquals(3 to 3, computeStreaks(days, today))
    }

    @Test
    fun streaks_brokenCurrent_bestIsOlder() {
        val days = listOf(1, 2, 3, 4, 12, 13).map { d(2026, 3, it).toEpochDay() }
        assertEquals(0 to 4, computeStreaks(days, today))
    }

    @Test
    fun streaks_currentSmallerThanBest() {
        val days = listOf(1, 2, 3, 4, 14, 15).map { d(2026, 3, it).toEpochDay() }
        assertEquals(2 to 4, computeStreaks(days, today))
    }

    @Test
    fun streaks_futureIgnoredAndDuplicatesTolerated() {
        val days = listOf(14, 15, 15, 16, 17, 18).map { d(2026, 3, it).toEpochDay() }
        assertEquals(2 to 2, computeStreaks(days, today))
    }

    @Test
    fun streaks_onlyOlderThanYesterday() {
        assertEquals(0 to 1, computeStreaks(listOf(d(2026, 3, 10).toEpochDay()), today))
    }

    // ---- computePropertyStats

    private fun values(property: EventProperty, vararg v: PropertyValue?) =
        v.map { entry(d(2026, 3, 1), values = if (it == null) emptyMap() else mapOf(property.id to it)) }

    @Test
    fun property_numeric() {
        val p = prop(PropertyKind.NUMBER)
        val s = computePropertyStats(
            p,
            values(p, PropertyValue.Number(2.0), PropertyValue.Number(5.0), null, PropertyValue.Number(5.0)),
        ) as PropertyStats.Numeric
        assertEquals(3, s.valueCount)
        assertEquals(12.0, s.sum, 1e-9)
        assertEquals(4.0, s.average, 1e-9)
        assertEquals(2.0, s.min, 1e-9)
        assertEquals(5.0, s.max, 1e-9)
    }

    @Test
    fun property_duration() {
        val p = prop(PropertyKind.DURATION)
        val s = computePropertyStats(p, values(p, PropertyValue.Duration(30), PropertyValue.Duration(45)))
            as PropertyStats.Numeric
        assertEquals(75.0, s.sum, 1e-9)
        assertEquals(37.5, s.average, 1e-9)
        assertEquals(30.0, s.min, 1e-9)
        assertEquals(45.0, s.max, 1e-9)
    }

    @Test
    fun property_boolean() {
        val p = prop(PropertyKind.BOOLEAN)
        val s = computePropertyStats(
            p,
            values(p, PropertyValue.Bool(true), PropertyValue.Bool(false), PropertyValue.Bool(true)),
        ) as PropertyStats.Bool
        assertEquals(3, s.valueCount)
        assertEquals(2, s.yes)
        assertEquals(1, s.no)
    }

    @Test
    fun property_text() {
        val p = prop(PropertyKind.TEXT)
        val s = computePropertyStats(p, values(p, PropertyValue.Text("a"), null, PropertyValue.Text("b")))
        assertEquals(PropertyStats.Text(p, 2), s)
    }

    private val morning = PropertyOption("m", "Morning", 0)
    private val evening = PropertyOption("e", "Evening", 1)
    private val oldOpt = PropertyOption("o", "Old", 2, archived = true)
    private val oldUnused = PropertyOption("u", "Unused", 3, archived = true)

    @Test
    fun property_multiChoice_countsExceedValueCount() {
        val p = prop(PropertyKind.MULTI_CHOICE, listOf(morning, evening))
        val s = computePropertyStats(
            p,
            values(p, PropertyValue.Choice(setOf("m", "e")), PropertyValue.Choice(setOf("m"))),
        ) as PropertyStats.Choice
        assertEquals(2, s.valueCount)
        assertEquals(listOf(morning to 2, evening to 1), s.options)
    }

    @Test
    fun property_choice_archivedUsedIncludedUnusedExcluded_inOptionOrder() {
        // Options deliberately declared out of order.
        val p = prop(PropertyKind.SINGLE_CHOICE, listOf(oldUnused, oldOpt, evening, morning))
        val s = computePropertyStats(
            p,
            values(
                p,
                PropertyValue.Choice(setOf("o")),
                PropertyValue.Choice(setOf("m")),
                PropertyValue.Choice(setOf("zzz")),
            ),
        ) as PropertyStats.Choice
        assertEquals(listOf(morning to 1, evening to 0, oldOpt to 1), s.options)
        assertEquals(3, s.valueCount) // the unknown id still counts as an entry with a value, but no option
    }

    @Test
    fun property_emptyChoiceIsNoValue() {
        val p = prop(PropertyKind.MULTI_CHOICE, listOf(morning))
        assertNull(computePropertyStats(p, values(p, PropertyValue.Choice(emptySet()))))
    }

    @Test
    fun property_mismatchedKindsIgnored() {
        val p = prop(PropertyKind.NUMBER)
        val s = computePropertyStats(
            p,
            values(p, PropertyValue.Text("x"), PropertyValue.Duration(3), PropertyValue.Number(7.0)),
        ) as PropertyStats.Numeric
        assertEquals(1, s.valueCount)
        assertEquals(7.0, s.sum, 1e-9)
        assertNull(computePropertyStats(prop(PropertyKind.BOOLEAN), values(p, PropertyValue.Number(1.0))))
    }

    @Test
    fun property_noValuesIsNull() {
        val p = prop(PropertyKind.NUMBER)
        assertNull(computePropertyStats(p, emptyList()))
        assertNull(computePropertyStats(p, values(p, null)))
    }

    // ---- buildSeries

    @Test
    fun series_dayBuckets() {
        val week = period(PeriodKind.WEEK, d(2026, 3, 12), d(2026, 3, 18))
        val s =
            buildSeries(
                listOf(entry(d(2026, 3, 13)), entry(d(2026, 3, 14), EntryState.NOT_HAPPENED)),
                week,
                today,
                d(2026, 3, 13),
            )
        assertEquals(7, s.size)
        assertEquals(d(2026, 3, 12), s[0].start)
        assertEquals(d(2026, 3, 12), s[0].end)
        assertEquals(0, s[0].applicableDays) // before firstTracked
        assertEquals(SeriesBucket(d(2026, 3, 13), d(2026, 3, 13), 1, 1), s[1])
        assertEquals(0, s[2].happened)
        assertEquals(1, s[2].applicableDays)
        assertEquals(0, s[4].applicableDays) // after today (16)
        assertEquals(1, s[3].applicableDays) // today
    }

    @Test
    fun series_yearMonthBuckets() {
        val year = period(PeriodKind.YEAR, d(2026, 1, 1), d(2026, 12, 31))
        val s = buildSeries(
            listOf(entry(d(2026, 1, 31)), entry(d(2026, 2, 1)), entry(d(2026, 3, 15)), entry(d(2026, 4, 1))),
            year,
            today,
            d(2026, 1, 15),
        )
        assertEquals(12, s.size)
        assertEquals(d(2026, 2, 28), s[1].end)
        assertEquals(SeriesBucket(d(2026, 1, 1), d(2026, 1, 31), 1, 17), s[0])
        assertEquals(SeriesBucket(d(2026, 2, 1), d(2026, 2, 28), 1, 28), s[1])
        assertEquals(SeriesBucket(d(2026, 3, 1), d(2026, 3, 31), 1, 15), s[2])
        assertEquals(SeriesBucket(d(2026, 4, 1), d(2026, 4, 30), 0, 0), s[3]) // future entry not counted
    }

    @Test
    fun series_customWeekBuckets_lastShorter() {
        val p = period(PeriodKind.CUSTOM, d(2026, 2, 1), d(2026, 3, 11)) // 39 days -> WEEK
        assertEquals(BucketSize.WEEK, p.bucketSize)
        val s = buildSeries(emptyList(), p, today, d(2026, 1, 1))
        assertEquals(6, s.size)
        assertEquals(d(2026, 2, 7), s[0].end)
        assertEquals(d(2026, 2, 8), s[1].start)
        assertEquals(d(2026, 3, 7), s[4].end)
        assertEquals(SeriesBucket(d(2026, 3, 8), d(2026, 3, 11), 0, 4), s[5])
    }

    @Test
    fun series_customMonthBuckets_clampedToPeriod() {
        val p = period(PeriodKind.CUSTOM, d(2025, 11, 20), d(2026, 3, 10)) // > 26 weeks? 111 days -> WEEK
        assertEquals(BucketSize.WEEK, p.bucketSize)
        val long = period(PeriodKind.CUSTOM, d(2025, 8, 20), d(2026, 3, 10))
        assertEquals(BucketSize.MONTH, long.bucketSize)
        val s = buildSeries(listOf(entry(d(2025, 8, 25))), long, today, d(2025, 1, 1))
        assertEquals(8, s.size)
        assertEquals(SeriesBucket(d(2025, 8, 20), d(2025, 8, 31), 1, 12), s[0])
        assertEquals(SeriesBucket(d(2026, 3, 1), d(2026, 3, 10), 0, 10), s[7])
        assertEquals(long.dayCount, s.sumOf { it.applicableDays })
    }

    // ---- yearHeatmap

    @Test
    fun heatmap_nonLeapYear() {
        val h = yearHeatmap(
            listOf(entry(d(2026, 1, 1), count = 2), entry(d(2026, 1, 2), EntryState.NOT_HAPPENED, count = 4)),
            2026,
            today,
        )
        assertEquals(365, h.size)
        assertEquals(d(2026, 1, 1), h.first().date)
        assertEquals(d(2026, 12, 31), h.last().date)
        assertEquals(HeatDay(d(2026, 1, 1), EntryState.HAPPENED, 2, false), h[0])
        assertEquals(HeatDay(d(2026, 1, 2), EntryState.NOT_HAPPENED, 0, false), h[1])
        assertEquals(HeatDay(d(2026, 1, 3), null, 0, false), h[2])
        assertTrue(h.first { it.date == today }.future.not())
        assertTrue(h.first { it.date == today.plusDays(1) }.future)
    }

    @Test
    fun heatmap_leapYear_ignoresOtherYears() {
        val h = yearHeatmap(listOf(entry(d(2024, 2, 29)), entry(d(2025, 2, 28))), 2024, today)
        assertEquals(366, h.size)
        assertEquals(EntryState.HAPPENED, h.first { it.date == d(2024, 2, 29) }.state)
        assertEquals(1, h.count { it.state != null })
        assertTrue(h.none { it.future })
    }

    @Test
    fun heatmap_futureYear() {
        assertTrue(yearHeatmap(emptyList(), 2027, today).all { it.future })
    }

    // ---- customFrequencies

    private var seq = 0

    private fun custom(text: String, date: LocalDate, createdAt: Long) =
        CustomEntry("c${seq++}", date.toEpochDay(), text, null, createdAt)

    @Test
    fun custom_groupsByNormalizedTextCountsDistinctDays_latestSpelling() {
        val entries = listOf(
            custom("Dentist", d(2026, 3, 1), 10),
            custom(" dentist ", d(2026, 3, 1), 20), // same day: counted once
            custom("DENTIST", d(2026, 3, 5), 30),
            custom("Dentist", d(2026, 2, 5), 99), // outside period
            custom("Party", d(2026, 3, 2), 5),
        )
        val r = customFrequencies(entries, march)
        assertEquals(listOf(CustomFrequency("dentist", "DENTIST", 2), CustomFrequency("party", "Party", 1)), r)
    }

    @Test
    fun custom_tieBreaks() {
        val entries = listOf(
            custom("b", d(2026, 3, 1), 10),
            custom("a", d(2026, 3, 2), 10), // same days, same latest createdAt -> text order
            custom("c", d(2026, 3, 3), 50), // same days, newer -> first
            custom("d", d(2026, 3, 4), 1),
            custom("d", d(2026, 3, 5), 2), // 2 days -> before all
        )
        assertEquals(listOf("d", "c", "a", "b"), customFrequencies(entries, march).map { it.textNorm })
    }

    @Test
    fun custom_empty() {
        assertTrue(customFrequencies(emptyList(), march).isEmpty())
        assertNotNull(customFrequencies(listOf(custom("x", d(2026, 5, 1), 1)), march))
        assertTrue(customFrequencies(listOf(custom("x", d(2026, 5, 1), 1)), march).isEmpty())
    }
}
