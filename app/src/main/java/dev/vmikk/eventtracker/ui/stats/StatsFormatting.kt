package dev.vmikk.eventtracker.ui.stats

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.stats.PropertyStats
import dev.vmikk.eventtracker.ui.day.SUMMARY_SEPARATOR
import dev.vmikk.eventtracker.ui.day.SummaryText
import dev.vmikk.eventtracker.ui.day.formatDuration
import dev.vmikk.eventtracker.ui.day.formatNumber
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/** Localised phrases of the stats cards; implemented over Android resources in the UI and by a fake in tests. */
interface StatsText : SummaryText {
    /** Placeholder shown instead of a percentage when no day applies. */
    fun noData(): String

    /** "12 of 31 days". The plural form follows [applicable]. */
    fun daysOf(happened: Int, applicable: Int): String

    fun didntHappen(count: Int): String

    fun streak(current: Int, best: Int): String

    fun total(count: Int): String

    fun labelled(name: String, summary: String): String

    fun sumAverage(sum: String, average: String): String

    fun yes(percent: String): String

    fun topOption(label: String, count: Int): String

    fun filled(count: Int): String

    fun percentDescription(percent: String): String

    fun chartDescription(name: String, summary: String): String
}

/** Everything a stats card shows, already formatted. [description] is the single TalkBack description of the card. */
data class CardTexts(
    val percent: String,
    val daysLine: String,
    val streakLine: String?,
    val totalLine: String?,
    val propertyLines: List<String>,
    val chartDescription: String,
    val description: String,
)

/** Maximum number of property lines on a card. */
const val MAX_CARD_PROPERTIES = 2

/** Whole-number percentage of [ratio] (0..1) in [locale], e.g. `67%`. */
fun formatPercent(ratio: Double, locale: Locale): String = NumberFormat.getPercentInstance(locale).apply {
    maximumFractionDigits = 0
}.format(ratio.coerceIn(0.0, 1.0))

/** Compact one-line summary of [stats] prefixed with the property name, or null when there is nothing to show. */
fun summarizeProperty(stats: PropertyStats, text: StatsText): String? {
    val summary = when (stats) {
        is PropertyStats.Numeric -> numericSummary(stats, text)

        is PropertyStats.Bool -> {
            val answered = stats.yes + stats.no
            if (answered == 0) null else text.yes(formatPercent(stats.yes.toDouble() / answered, text.locale))
        }

        is PropertyStats.Choice -> stats.options.filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.let { (option, count) -> text.topOption(option.label, count) }

        is PropertyStats.Text -> if (stats.valueCount > 0) text.filled(stats.valueCount) else null
    }
    return summary?.let { text.labelled(stats.property.name, it) }
}

private fun numericSummary(stats: PropertyStats.Numeric, text: StatsText): String {
    val unit = stats.property.unit?.takeIf { it.isNotBlank() }
    val (sum, average) = if (stats.property.kind == PropertyKind.DURATION) {
        formatDuration(stats.sum.roundToInt(), text) to formatDuration(stats.average.roundToInt(), text)
    } else {
        fun number(value: Double) = formatNumber(value, text.locale).let { if (unit == null) it else "$it $unit" }
        number(stats.sum) to formatNumber(stats.average, text.locale)
    }
    return text.sumAverage(sum, average)
}

/** Formats [card] for display. */
fun cardTexts(card: TypeStatsCardUi, text: StatsText): CardTexts {
    val stats = card.stats
    val percent = if (stats.applicableDays == 0) {
        text.noData()
    } else {
        formatPercent(stats.happenedRatio, text.locale)
    }
    val daysOf = text.daysOf(stats.happenedDays, stats.applicableDays)
    val daysLine = if (stats.notHappenedDays > 0) {
        daysOf + SUMMARY_SEPARATOR + text.didntHappen(stats.notHappenedDays)
    } else {
        daysOf
    }
    val streakLine = if (stats.bestStreak > 0) text.streak(stats.currentStreak, stats.bestStreak) else null
    val totalLine = if (stats.totalCount > stats.happenedDays) text.total(stats.totalCount) else null
    val propertyLines = stats.properties.mapNotNull { summarizeProperty(it, text) }.take(MAX_CARD_PROPERTIES)
    val chartDescription = text.chartDescription(card.type.name, daysOf)
    val description = listOfNotNull(
        card.type.name,
        if (stats.applicableDays == 0) null else text.percentDescription(percent),
        daysLine,
        streakLine,
        totalLine,
    ).plus(propertyLines).joinToString(". ")
    return CardTexts(percent, daysLine, streakLine, totalLine, propertyLines, chartDescription, description)
}

private class ResourceStatsText(private val resources: Resources) : StatsText {
    override val locale: Locale = resources.configuration.locales[0]

    override fun count(count: Int) = resources.getString(R.string.day_count_format, count)

    override fun hours(hours: Int) = resources.getString(R.string.day_duration_hours, hours)

    override fun minutes(minutes: Int) = resources.getString(R.string.day_duration_minutes, minutes)

    override fun hoursMinutes(hours: Int, minutes: Int) =
        resources.getString(R.string.day_duration_hours_minutes, hours, minutes)

    override fun negated(name: String) = resources.getString(R.string.day_value_negated, name)

    override fun noData() = resources.getString(R.string.stats_no_data)

    override fun daysOf(happened: Int, applicable: Int) =
        resources.getQuantityString(R.plurals.stats_days_of, applicable, happened, applicable)

    override fun didntHappen(count: Int) = resources.getQuantityString(R.plurals.stats_didnt_happen, count, count)

    override fun streak(current: Int, best: Int) = resources.getString(R.string.stats_streak, current, best)

    override fun total(count: Int) = resources.getQuantityString(R.plurals.stats_total_count, count, count)

    override fun labelled(name: String, summary: String) =
        resources.getString(R.string.stats_property_labelled, name, summary)

    override fun sumAverage(sum: String, average: String) =
        resources.getString(R.string.stats_property_sum_avg, sum, average)

    override fun yes(percent: String) = resources.getString(R.string.stats_property_yes, percent)

    override fun topOption(label: String, count: Int) =
        resources.getString(R.string.stats_property_top_option, label, count)

    override fun filled(count: Int) = resources.getString(R.string.stats_property_filled, count)

    override fun percentDescription(percent: String) =
        resources.getString(R.string.stats_card_percent_description, percent)

    override fun chartDescription(name: String, summary: String) =
        resources.getString(R.string.stats_card_chart_description, name, summary)
}

/** Resource-backed [StatsText] that follows configuration changes. */
@Composable
fun rememberStatsText(): StatsText {
    val resources = LocalResources.current
    return remember(resources) { ResourceStatsText(resources) }
}
