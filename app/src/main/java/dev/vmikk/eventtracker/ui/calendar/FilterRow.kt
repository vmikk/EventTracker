package dev.vmikk.eventtracker.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.ui.components.EventTypeIcon
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/** Chips for filtering the calendar markers by event type, plus a "clear" chip while a filter is active. */
@Composable
fun FilterRow(
    types: List<EventType>,
    activeFilter: Set<String>,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (activeFilter.isNotEmpty()) {
            item(key = "clear") {
                AssistChip(onClick = onClear, label = { Text(stringResource(R.string.calendar_filter_clear)) })
            }
        }
        items(types, key = { it.id }) { type ->
            FilterChip(
                selected = type.id in activeFilter,
                onClick = { onToggle(type.id) },
                label = { Text(type.name) },
                leadingIcon = { EventTypeIcon(type.emoji, type.color, size = 20.dp, label = type.name) },
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun FilterRowPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            FilterRow(PreviewCells.types, setOf("w"), onToggle = {}, onClear = {})
        }
    }
}
