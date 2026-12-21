package dev.vmikk.eventtracker.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Compact list of the selected day's entries, shown below the grid. */
@Composable
fun SelectedDayPreview(preview: DayPreviewUi, modifier: Modifier = Modifier) {
    val title = remember(preview.date) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).format(preview.date)
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (preview.items.isEmpty()) {
            Text(
                stringResource(R.string.calendar_preview_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        preview.items.forEach { item -> PreviewRow(item) }
    }
}

@Composable
private fun PreviewRow(item: MarkerUi) {
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (item) {
            is MarkerUi.Event -> {
                val notHappened = item.state == EntryState.NOT_HAPPENED
                MarkerView(item, 24.dp)
                Text(
                    item.name,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (notHappened) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f),
                )
                if (notHappened) {
                    Text(
                        stringResource(R.string.calendar_state_not_happened),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            is MarkerUi.Custom -> {
                MarkerView(item, 24.dp)
                Text(item.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SelectedDayPreviewPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { SelectedDayPreview(PreviewCells.preview) }
    }
}
