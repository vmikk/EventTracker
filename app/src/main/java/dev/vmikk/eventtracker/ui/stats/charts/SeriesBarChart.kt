package dev.vmikk.eventtracker.ui.stats.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.domain.stats.SeriesBucket
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Fill levels of one bar, as fractions of the bucket's length in days (0..1). */
data class BarLevels(val applicable: Float, val happened: Float)

/** Pure mapping used by [SeriesBarChart]: a full bar = every day of the bucket happened. */
fun barLevels(bucket: SeriesBucket): BarLevels {
    val days = (ChronoUnit.DAYS.between(bucket.start, bucket.end) + 1).toFloat()
    return BarLevels(
        applicable = (bucket.applicableDays / days).coerceIn(0f, 1f),
        happened = (bucket.happened / days).coerceIn(0f, 1f),
    )
}

/**
 * Bar chart of a [SeriesBucket] series: a faint track for the applicable part of each bucket and a [color] bar for
 * the happened part. Not interactive; pass a [description] summarizing the data for accessibility.
 */
@Composable
fun SeriesBarChart(
    buckets: List<SeriesBucket>,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
) {
    // Visible on surface and on card containers (surfaceVariant would vanish on cards).
    val track = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description },
    ) {
        if (buckets.isEmpty()) return@Canvas
        val slot = size.width / buckets.size
        val gap = (slot * GAP_FRACTION).coerceAtMost(MAX_GAP.toPx())
        val barWidth = (slot - gap).coerceAtLeast(1f)
        val radius = CornerRadius((barWidth / 2).coerceAtMost(MAX_RADIUS.toPx()))
        buckets.forEachIndexed { index, bucket ->
            val levels = barLevels(bucket)
            val x = index * slot + gap / 2
            if (levels.applicable > 0f) {
                val h = size.height * levels.applicable
                drawRoundRect(track, Offset(x, size.height - h), Size(barWidth, h), radius)
            }
            if (levels.happened > 0f) {
                val h = (size.height * levels.happened).coerceAtLeast(MIN_BAR.toPx())
                drawRoundRect(color, Offset(x, size.height - h), Size(barWidth, h), radius)
            }
        }
    }
}

private const val GAP_FRACTION = 0.25f
private val MAX_GAP = 4.dp
private val MAX_RADIUS = 3.dp
private val MIN_BAR = 2.dp

@PreviewLightDark
@Composable
private fun SeriesBarChartPreview() {
    val start = LocalDate.of(2026, 12, 1)
    val buckets = (0 until 31).map { i ->
        val day = start.plusDays(i.toLong())
        SeriesBucket(day, day, happened = if (i % 3 == 0 || i % 5 == 0) 1 else 0, applicableDays = if (i < 19) 1 else 0)
    }
    TrackerTheme(dynamicColor = false) {
        Surface { SeriesBarChart(buckets, Color(0xFF1E88E5), description = "") }
    }
}
