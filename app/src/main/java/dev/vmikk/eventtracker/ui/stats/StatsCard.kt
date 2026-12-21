package dev.vmikk.eventtracker.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.ui.components.EventTypeIcon
import dev.vmikk.eventtracker.ui.stats.charts.SeriesBarChart
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/** One event type's statistics. TalkBack reads a single merged description; the contents are hidden from it. */
@Composable
fun StatsCard(card: TypeStatsCardUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val texts = cardTexts(card, rememberStatsText())
    val type = card.type
    Card(onClick = onClick, modifier = modifier.fillMaxWidth().semantics { contentDescription = texts.description }) {
        Column(
            Modifier
                .padding(16.dp)
                .clearAndSetSemantics { },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EventTypeIcon(type.emoji, type.color, size = 32.dp, label = type.name)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = type.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (type.archived) {
                        Text(
                            text = stringResource(R.string.stats_archived_tag),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = texts.percent,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            CardLine(texts.daysLine)
            texts.streakLine?.let { CardLine(it) }
            texts.totalLine?.let { CardLine(it) }
            texts.propertyLines.forEach { CardLine(it) }
            SeriesBarChart(card.stats.series, Color(type.color), texts.chartDescription)
        }
    }
}

@Composable
private fun CardLine(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@PreviewLightDark
@Composable
private fun StatsCardPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { StatsCard(StatsPreviewData.cards.first(), onClick = {}, Modifier.padding(16.dp)) }
    }
}
