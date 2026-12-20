package dev.vmikk.eventtracker.ui.stats

import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyOption
import dev.vmikk.eventtracker.domain.stats.PropertyStats
import dev.vmikk.eventtracker.domain.stats.TypeStats
import java.time.DayOfWeek
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private object FakeStatsText : StatsText {
    override val locale: Locale = Locale.US

    override fun count(count: Int) = "×$count"

    override fun hours(hours: Int) = "$hours h"

    override fun minutes(minutes: Int) = "$minutes min"

    override fun hoursMinutes(hours: Int, minutes: Int) = "$hours h $minutes min"

    override fun negated(name: String) = "$name: no"

    override fun noData() = "—"

    override fun daysOf(happened: Int, applicable: Int) = "$happened of $applicable days"

    override fun didntHappen(count: Int) = "$count didn't happen"

    override fun streak(current: Int, best: Int) = "🔥 $current · best $best"

    override fun total(count: Int) = "×$count total"

    override fun labelled(name: String, summary: String) = "$name: $summary"

    override fun sumAverage(sum: String, average: String) = "Σ $sum · avg $average"

    override fun yes(percent: String) = "Yes $percent"

    override fun topOption(label: String, count: Int) = "$label $count×"

    override fun filled(count: Int) = "filled $count×"

    override fun percentDescription(percent: String) = "$percent of days"

    override fun chartDescription(name: String, summary: String) = "$name: $summary"
}

class StatsFormattingTest {
    private fun property(kind: PropertyKind, name: String = "P", unit: String? = null) =
        EventProperty("p", "t", name, kind, unit = unit, sortOrder = 0)

    private fun summary(stats: PropertyStats) = summarizeProperty(stats, FakeStatsText)

    @Test
    fun `percent is rounded and clamped`() {
        assertEquals("67%", formatPercent(2.0 / 3, Locale.US))
        assertEquals("0%", formatPercent(0.0, Locale.US))
        assertEquals("100%", formatPercent(1.0, Locale.US))
        assertEquals("100%", formatPercent(1.5, Locale.US))
    }

    @Test
    fun `numeric property shows sum and average with unit`() {
        val stats = PropertyStats.Numeric(property(PropertyKind.NUMBER, "Distance", "km"), 8, 42.5, 5.3125, 2.0, 10.0)
        assertEquals("Distance: Σ 42.5 km · avg 5.31", summary(stats))
    }

    @Test
    fun `numeric property without unit`() {
        val stats = PropertyStats.Numeric(property(PropertyKind.NUMBER, "Pages"), 2, 30.0, 15.0, 10.0, 20.0)
        assertEquals("Pages: Σ 30 · avg 15", summary(stats))
    }

    @Test
    fun `duration property is formatted as hours and minutes`() {
        val stats = PropertyStats.Numeric(property(PropertyKind.DURATION, "Time"), 4, 330.0, 82.5, 30.0, 120.0)
        assertEquals("Time: Σ 5 h 30 min · avg 1 h 23 min", summary(stats))
        val short = PropertyStats.Numeric(property(PropertyKind.DURATION, "Time"), 1, 45.0, 45.0, 45.0, 45.0)
        assertEquals("Time: Σ 45 min · avg 45 min", summary(short))
    }

    @Test
    fun `boolean property shows share of yes`() {
        assertEquals(
            "With friends: Yes 60%",
            summary(PropertyStats.Bool(property(PropertyKind.BOOLEAN, "With friends"), 5, 3, 2)),
        )
        assertNull(summary(PropertyStats.Bool(property(PropertyKind.BOOLEAN), 0, 0, 0)))
    }

    @Test
    fun `choice property shows the top option and keeps option order on ties`() {
        val morning = PropertyOption("m", "Morning", 0)
        val evening = PropertyOption("e", "Evening", 1)
        val prop = property(PropertyKind.SINGLE_CHOICE, "Time of day")
        assertEquals(
            "Time of day: Morning 7×",
            summary(PropertyStats.Choice(prop, 9, listOf(morning to 7, evening to 2))),
        )
        assertEquals(
            "Time of day: Morning 3×",
            summary(PropertyStats.Choice(prop, 6, listOf(morning to 3, evening to 3))),
        )
        assertNull(summary(PropertyStats.Choice(prop, 0, listOf(morning to 0, evening to 0))))
    }

    @Test
    fun `text property shows how often it was filled`() {
        assertEquals("Note: filled 3×", summary(PropertyStats.Text(property(PropertyKind.TEXT, "Note"), 3)))
        assertNull(summary(PropertyStats.Text(property(PropertyKind.TEXT), 0)))
    }

    private fun card(
        applicable: Int = 31,
        happened: Int = 10,
        notHappened: Int = 0,
        total: Int = happened,
        best: Int = 4,
        properties: List<PropertyStats> = emptyList(),
    ): TypeStatsCardUi {
        val type = StatsPreviewData.cards[1].type
        return TypeStatsCardUi(
            type,
            TypeStats(
                typeId = type.id,
                applicableDays = applicable,
                happenedDays = happened,
                notHappenedDays = notHappened,
                unsetDays = applicable - happened - notHappened,
                happenedRatio = if (applicable == 0) 0.0 else happened.toDouble() / applicable,
                totalCount = total,
                currentStreak = 2,
                bestStreak = best,
                properties = properties,
                series = emptyList(),
                weekdays = DayOfWeek.entries.associateWith { 0 },
            ),
        )
    }

    @Test
    fun `card texts of a simple card`() {
        val texts = cardTexts(card(), FakeStatsText)
        assertEquals("32%", texts.percent)
        assertEquals("10 of 31 days", texts.daysLine)
        assertEquals("🔥 2 · best 4", texts.streakLine)
        assertNull(texts.totalLine)
        assertEquals("Coffee: 10 of 31 days", texts.chartDescription)
        assertEquals("Coffee. 32% of days. 10 of 31 days. 🔥 2 · best 4", texts.description)
    }

    @Test
    fun `card shows not-happened and total when they add information`() {
        val texts = cardTexts(card(happened = 10, notHappened = 3, total = 25), FakeStatsText)
        assertEquals("10 of 31 days · 3 didn't happen", texts.daysLine)
        assertEquals("×25 total", texts.totalLine)
    }

    @Test
    fun `card without applicable days shows a dash and no streak`() {
        val texts = cardTexts(card(applicable = 0, happened = 0, best = 0), FakeStatsText)
        assertEquals("—", texts.percent)
        assertNull(texts.streakLine)
        assertEquals("Coffee. 0 of 0 days", texts.description)
    }

    @Test
    fun `card shows at most two property lines`() {
        val props = List(3) { PropertyStats.Text(property(PropertyKind.TEXT, "N$it"), it + 1) }
        assertEquals(
            listOf("N0: filled 1×", "N1: filled 2×"),
            cardTexts(card(properties = props), FakeStatsText).propertyLines,
        )
    }
}
