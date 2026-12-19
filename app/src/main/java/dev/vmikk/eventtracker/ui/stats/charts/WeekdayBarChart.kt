package dev.vmikk.eventtracker.ui.stats.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.DayOfWeek
import java.time.format.TextStyle

/**
 * Seven bars (days it happened per weekday) ordered from [weekStart], normalised to the largest count, with a narrow
 * weekday letter under each bar. Not interactive; [description] lists the counts for accessibility.
 */
@Composable
fun WeekdayBarChart(
    counts: Map<DayOfWeek, Int>,
    weekStart: DayOfWeek,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 96.dp,
) {
    val locale = LocalConfiguration.current.locales[0]
    val days = weekdayOrder(weekStart)
    val levels = normalizeToMax(days.map { counts[it] ?: 0 })
    val track = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val slot = size.width / days.size
            val gap = slot * GAP_FRACTION
            val barWidth = slot - gap
            val radius = CornerRadius(minOf(barWidth / 2, MAX_RADIUS.toPx()))
            levels.forEachIndexed { index, level ->
                val x = index * slot + gap / 2
                drawRoundRect(track, Offset(x, 0f), Size(barWidth, size.height), radius)
                if (level > 0f) {
                    val h = (size.height * level).coerceAtLeast(MIN_BAR.toPx())
                    drawRoundRect(color, Offset(x, size.height - h), Size(barWidth, h), radius)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics {}, verticalAlignment = Alignment.Top) {
            days.forEach { day ->
                Text(
                    text = day.getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private const val GAP_FRACTION = 0.3f
private val MAX_RADIUS = 4.dp
private val MIN_BAR = 3.dp

@PreviewLightDark
@Composable
private fun WeekdayBarChartPreview() {
    val counts = DayOfWeek.entries.associateWith { (it.value * 2) % 7 }
    TrackerTheme(dynamicColor = false) {
        Surface {
            WeekdayBarChart(counts, DayOfWeek.MONDAY, Color(0xFF1E88E5), description = "", Modifier.padding(16.dp))
        }
    }
}

@PreviewLightDark
@Composable
private fun WeekdayBarChartEmptyPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            WeekdayBarChart(
                DayOfWeek.entries.associateWith { 0 },
                DayOfWeek.SUNDAY,
                Color(0xFF1E88E5),
                description = "",
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
