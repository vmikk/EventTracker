package dev.vmikk.eventtracker.ui.stats.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.stats.HeatDay
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

private const val INTENSITY_1 = 0.45f
private const val INTENSITY_2 = 0.7f
private const val CELL_RADIUS_FRACTION = 0.2f
private val MIN_CELL = 8.dp
private val GAP = 2.dp
private val LABEL_HEIGHT = 16.dp
private val LEGEND_CELL = 12.dp

/** Fill/outline of one [HeatLevel] for [color] (the type color). */
private class HeatPalette(val color: Color, val unsetFill: Color, val notHappenedLine: Color) {
    fun fill(level: HeatLevel): Color? = when (level) {
        HeatLevel.FUTURE, HeatLevel.NOT_HAPPENED -> null
        HeatLevel.UNSET -> unsetFill
        HeatLevel.HAPPENED_1 -> color.copy(alpha = INTENSITY_1)
        HeatLevel.HAPPENED_2 -> color.copy(alpha = INTENSITY_2)
        HeatLevel.HAPPENED_3 -> color
    }
}

private fun DrawScope.drawCell(palette: HeatPalette, level: HeatLevel, topLeft: Offset, edge: Float) {
    val radius = CornerRadius(edge * CELL_RADIUS_FRACTION)
    palette.fill(level)?.let { drawRoundRect(it, topLeft, Size(edge, edge), radius) }
    if (level == HeatLevel.NOT_HAPPENED) {
        val stroke = 1.dp.toPx()
        drawRoundRect(
            palette.notHappenedLine,
            topLeft + Offset(stroke / 2, stroke / 2),
            Size(edge - stroke, edge - stroke),
            radius,
            style = Stroke(stroke),
        )
    }
}

@Composable
private fun rememberPalette(color: Color) = HeatPalette(
    color = color,
    unsetFill = MaterialTheme.colorScheme.surfaceVariant,
    notHappenedLine = MaterialTheme.colorScheme.outline,
)

/**
 * GitHub-style heatmap of one year: a column per week (starting at [weekStart]), a row per weekday, month names above
 * and a legend below. Cell size fits the available width; below 8 dp per cell the grid scrolls horizontally instead.
 * [days] = every day of [year] in order (see `yearHeatmap`).
 */
@Composable
fun YearHeatmap(
    year: Int,
    days: List<HeatDay>,
    weekStart: DayOfWeek,
    color: Color,
    scrollToEnd: Boolean,
    modifier: Modifier = Modifier,
) {
    val summary = summarizeHeatmap(days)
    val locale = LocalConfiguration.current.locales[0]
    val resources = LocalResources.current
    val months = happenedByMonth(days).joinToString(", ") { (month, count) ->
        resources.getString(
            R.string.stats_detail_heatmap_month_item,
            month.getDisplayName(TextStyle.SHORT, locale),
            count,
        )
    }
    val description = stringResource(
        R.string.stats_detail_heatmap_description,
        year,
        summary.happened,
        summary.notHappened,
        summary.unset,
    ) + ". " + stringResource(R.string.stats_detail_heatmap_months, months)
    val palette = rememberPalette(color)
    Column(modifier) {
        HeatmapGrid(year, days, weekStart, palette, scrollToEnd, description)
        HeatmapLegend(palette, Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun HeatmapGrid(
    year: Int,
    days: List<HeatDay>,
    weekStart: DayOfWeek,
    palette: HeatPalette,
    scrollToEnd: Boolean,
    description: String,
) {
    val locale = LocalConfiguration.current.locales[0]
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val columns = heatmapColumnCount(year, weekStart)
    val monthLabels = heatmapMonthLabels(year, weekStart)
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val sizing = with(density) {
            heatmapSizing(maxWidth.toPx(), columns, GAP.toPx(), MIN_CELL.toPx())
        }
        val gridWidth = with(density) { (sizing.cell * columns + GAP.toPx() * (columns - 1)).toDp() }
        val gridHeight = with(density) { (sizing.cell * ROWS + GAP.toPx() * (ROWS - 1)).toDp() }
        LaunchedEffect(year, sizing.scrolls, scrollToEnd) {
            if (sizing.scrolls && scrollToEnd) scroll.scrollTo(scroll.maxValue) else scroll.scrollTo(0)
        }
        Box(if (sizing.scrolls) Modifier.fillMaxWidth().horizontalScroll(scroll) else Modifier) {
            Canvas(
                Modifier
                    .width(gridWidth)
                    .height(gridHeight + LABEL_HEIGHT)
                    .semantics { contentDescription = description },
            ) {
                val step = sizing.cell + GAP.toPx()
                monthLabels.forEach { label ->
                    drawMonthLabel(
                        measurer,
                        label.month.getDisplayName(TextStyle.SHORT, locale),
                        label.column * step,
                        labelStyle,
                    )
                }
                days.forEach { day ->
                    val position = heatmapPosition(day.date, weekStart)
                    val topLeft = Offset(position.column * step, LABEL_HEIGHT.toPx() + position.row * step)
                    drawCell(palette, heatLevel(day), topLeft, sizing.cell)
                }
            }
        }
    }
}

private fun DrawScope.drawMonthLabel(
    measurer: TextMeasurer,
    text: String,
    x: Float,
    style: androidx.compose.ui.text.TextStyle,
) {
    drawText(measurer, text, Offset(x, 0f), style, maxLines = 1, softWrap = false)
}

@Composable
private fun HeatmapLegend(palette: HeatPalette, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LegendItem(palette, HeatLevel.HAPPENED_3, stringResource(R.string.stats_detail_legend_happened))
        Spacer(Modifier.width(16.dp))
        LegendItem(palette, HeatLevel.NOT_HAPPENED, stringResource(R.string.stats_detail_legend_not_happened))
        Spacer(Modifier.width(16.dp))
        LegendItem(palette, HeatLevel.UNSET, stringResource(R.string.stats_detail_legend_unset))
    }
}

@Composable
private fun LegendItem(palette: HeatPalette, level: HeatLevel, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(LEGEND_CELL).height(LEGEND_CELL)) { drawCell(palette, level, Offset.Zero, size.width) }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

private const val ROWS = 7

private fun sampleYear(): List<HeatDay> {
    val today = LocalDate.of(2026, 12, 17)
    return (0 until 365).map { i ->
        val date = LocalDate.of(2026, 1, 1).plusDays(i.toLong())
        val state = when {
            i % 7 == 0 -> EntryState.NOT_HAPPENED
            i % 3 == 0 -> EntryState.HAPPENED
            i % 11 == 0 -> EntryState.HAPPENED
            else -> null
        }
        HeatDay(date, state, count = if (state == EntryState.HAPPENED) 1 + i % 4 else 0, future = date.isAfter(today))
    }
}

@PreviewLightDark
@Composable
private fun YearHeatmapPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            YearHeatmap(
                2026,
                sampleYear(),
                DayOfWeek.MONDAY,
                Color(0xFF43A047),
                scrollToEnd = true,
                Modifier.padding(16.dp),
            )
        }
    }
}
