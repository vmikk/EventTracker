package dev.vmikk.eventtracker.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyOption
import dev.vmikk.eventtracker.domain.stats.PropertyStats
import dev.vmikk.eventtracker.ui.day.SummaryText
import dev.vmikk.eventtracker.ui.day.formatDuration
import dev.vmikk.eventtracker.ui.day.formatNumber
import dev.vmikk.eventtracker.ui.day.rememberSummaryText
import dev.vmikk.eventtracker.ui.stats.charts.proportion
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import kotlin.math.roundToInt

/** Aggregates of one property: figures for numbers/durations, proportion bars for yes/no and choices. */
@Composable
fun PropertyStatsBlock(stats: PropertyStats, color: Color, modifier: Modifier = Modifier) {
    val property = stats.property
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = if (property.archived) {
                stringResource(R.string.stats_detail_property_archived, property.name)
            } else {
                property.name
            },
            style = MaterialTheme.typography.titleSmall,
        )
        when (stats) {
            is PropertyStats.Numeric -> NumericBlock(stats)

            is PropertyStats.Bool -> BoolBlock(stats, color)

            is PropertyStats.Choice -> ChoiceBlock(stats, color)

            is PropertyStats.Text -> Text(
                pluralStringResource(R.plurals.stats_detail_text_filled, stats.valueCount, stats.valueCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NumericBlock(stats: PropertyStats.Numeric) {
    val text = rememberSummaryText()
    val property = stats.property
    val figures = listOf(
        R.string.stats_detail_numeric_sum to stats.sum,
        R.string.stats_detail_numeric_average to stats.average,
        R.string.stats_detail_numeric_min to stats.min,
        R.string.stats_detail_numeric_max to stats.max,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        figures.forEach { (label, value) ->
            val label = stringResource(label)
            val formatted = formatNumeric(property, value, text)
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(formatted, style = MaterialTheme.typography.titleMedium)
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatNumeric(property: EventProperty, value: Double, text: SummaryText): String =
    if (property.kind == PropertyKind.DURATION) {
        formatDuration(value.roundToInt(), text)
    } else {
        val number = formatNumber(value, text.locale)
        property.unit?.takeIf { it.isNotBlank() }?.let { "$number $it" } ?: number
    }

@Composable
private fun BoolBlock(stats: PropertyStats.Bool, color: Color) {
    val summary = stringResource(R.string.stats_detail_bool_summary, stats.yes, stats.no)
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(summary, style = MaterialTheme.typography.bodyMedium)
        ProportionBar(proportion(stats.yes, stats.valueCount), color)
    }
}

@Composable
private fun ChoiceBlock(stats: PropertyStats.Choice, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        stats.options.forEach { (option, count) ->
            val label = if (option.archived) {
                stringResource(R.string.stats_detail_option_archived, option.label)
            } else {
                option.label
            }
            val description = stringResource(R.string.stats_detail_choice_row, label, count)
            Column(Modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
                Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(
                        count.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ProportionBar(proportion(count, stats.valueCount), color, Modifier.clearAndSetSemantics {})
            }
        }
    }
}

@Composable
private fun ProportionBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { fraction },
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        color = color,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

private val previewOptions = listOf(
    PropertyOption("o1", "Morning", 0),
    PropertyOption("o2", "Evening", 1),
    PropertyOption("o3", "Night", 2, archived = true),
)

private fun previewProperty(id: String, name: String, kind: PropertyKind, unit: String? = null) =
    EventProperty(id, "t", name, kind, unit, if (kind.isChoice) previewOptions else emptyList(), 0)

@PreviewLightDark
@Composable
private fun PropertyStatsBlocksPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PropertyStatsBlock(
                    PropertyStats.Numeric(
                        previewProperty("p1", "Distance", PropertyKind.NUMBER, "km"),
                        4,
                        31.5,
                        7.9,
                        5.0,
                        10.0,
                    ),
                    Color(0xFF1E88E5),
                )
                PropertyStatsBlock(
                    PropertyStats.Numeric(
                        previewProperty("p2", "Time", PropertyKind.DURATION),
                        4,
                        200.0,
                        50.0,
                        30.0,
                        75.0,
                    ),
                    Color(0xFF1E88E5),
                )
                PropertyStatsBlock(
                    PropertyStats.Bool(previewProperty("p3", "With friends", PropertyKind.BOOLEAN), 5, 2, 3),
                    Color(0xFF1E88E5),
                )
                PropertyStatsBlock(
                    PropertyStats.Choice(
                        previewProperty("p4", "Time of day", PropertyKind.SINGLE_CHOICE),
                        6,
                        listOf(previewOptions[0] to 4, previewOptions[1] to 1, previewOptions[2] to 1),
                    ),
                    Color(0xFF1E88E5),
                )
                PropertyStatsBlock(
                    PropertyStats.Text(previewProperty("p5", "Notes", PropertyKind.TEXT), 3),
                    Color(0xFF1E88E5),
                )
            }
        }
    }
}
