package dev.vmikk.eventtracker.ui.day

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyValue
import java.util.Locale

/** Localised phrases the summary needs; implemented over Android resources in the UI and by a fake in tests. */
interface SummaryText {
    val locale: Locale

    fun count(count: Int): String

    fun hours(hours: Int): String

    fun minutes(minutes: Int): String

    fun hoursMinutes(hours: Int, minutes: Int): String

    /** Negative boolean, e.g. "With friends: no". */
    fun negated(name: String): String
}

private const val MINUTES_PER_HOUR = 60

/** Separator between the parts of a property summary line. */
const val SUMMARY_SEPARATOR = " · "

/** Human form of a duration: `45 min`, `1 h`, `1 h 30 min`. */
fun formatDuration(totalMinutes: Int, text: SummaryText): String {
    val hours = totalMinutes / MINUTES_PER_HOUR
    val minutes = totalMinutes % MINUTES_PER_HOUR
    return when {
        hours == 0 -> text.minutes(minutes)
        minutes == 0 -> text.hours(hours)
        else -> text.hoursMinutes(hours, minutes)
    }
}

/** Compact one-line form of a single value, or null when it has no displayable content. */
fun formatPropertyValue(property: EventProperty, value: PropertyValue, text: SummaryText): String? = when (value) {
    is PropertyValue.Number -> if (property.kind == PropertyKind.NUMBER) {
        val number = formatNumber(value.value, text.locale)
        property.unit?.takeIf { it.isNotBlank() }?.let { "$number $it" } ?: number
    } else {
        null
    }

    is PropertyValue.Duration -> formatDuration(value.minutes, text)

    is PropertyValue.Bool -> if (value.value) property.name else text.negated(property.name)

    is PropertyValue.Choice ->
        property.options
            .filter { it.id in value.optionIds }
            .sortedBy { it.sortOrder }
            .joinToString(", ") { it.label }
            .takeIf { it.isNotEmpty() }

    is PropertyValue.Text -> value.value.trim().takeIf { it.isNotEmpty() }
}

/**
 * Chip/preview summary: count (`×3`, only when above 1) followed by the values in property order, joined with ` · `.
 * Values of archived properties are included; unknown property ids are ignored. Null when there is nothing to show.
 */
fun summarizeEntry(
    count: Int,
    properties: List<EventProperty>,
    values: Map<String, PropertyValue>,
    text: SummaryText,
): String? {
    val parts = buildList {
        if (count > 1) add(text.count(count))
        properties.sortedBy { it.sortOrder }.forEach { property ->
            values[property.id]?.let { formatPropertyValue(property, it, text) }?.let(::add)
        }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(SUMMARY_SEPARATOR)
}

private class ResourceSummaryText(private val resources: Resources) : SummaryText {
    override val locale: Locale = resources.configuration.locales[0]

    override fun count(count: Int) = resources.getString(R.string.day_count_format, count)

    override fun hours(hours: Int) = resources.getString(R.string.day_duration_hours, hours)

    override fun minutes(minutes: Int) = resources.getString(R.string.day_duration_minutes, minutes)

    override fun hoursMinutes(hours: Int, minutes: Int) =
        resources.getString(R.string.day_duration_hours_minutes, hours, minutes)

    override fun negated(name: String) = resources.getString(R.string.day_value_negated, name)
}

/** Resource-backed [SummaryText] that follows configuration changes. */
@Composable
fun rememberSummaryText(): SummaryText {
    val resources = LocalResources.current
    return remember(resources) { ResourceSummaryText(resources) }
}
