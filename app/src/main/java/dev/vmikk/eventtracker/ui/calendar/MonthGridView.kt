package dev.vmikk.eventtracker.ui.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.ui.components.EventTypeIcon
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.LocalDate

/** One month page: 6 week rows of [DayCell]s, plus the long-press [quickMenu] anchored at its day. */
@Composable
fun MonthGridView(
    month: MonthUi,
    selectedDate: LocalDate,
    cellHeight: Dp,
    quickMenu: QuickMenuUi?,
    onDayClick: (LocalDate) -> Unit,
    onDayLongPress: (LocalDate) -> Unit,
    onQuickToggle: (LocalDate, String) -> Unit,
    onQuickMenuDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        month.weeks.forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { cell ->
                    Box(Modifier.weight(1f)) {
                        DayCell(
                            cell = cell,
                            selected = cell.date == selectedDate,
                            height = cellHeight,
                            onClick = { onDayClick(cell.date) },
                            onLongClick = { onDayLongPress(cell.date) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (quickMenu != null && quickMenu.date == cell.date) {
                            QuickMenu(quickMenu, onQuickToggle, onQuickMenuDismiss)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickMenu(menu: QuickMenuUi, onQuickToggle: (LocalDate, String) -> Unit, onDismiss: () -> Unit) {
    DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
        menu.items.forEach { item ->
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (item.happened) R.string.calendar_quick_unmark else R.string.calendar_quick_mark,
                            item.type.name,
                        ),
                    )
                },
                leadingIcon = { EventTypeIcon(item.type.emoji, item.type.color, label = item.type.name) },
                onClick = { onQuickToggle(menu.date, item.type.id) },
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun MonthGridPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            MonthGridView(
                month = PreviewCells.month,
                selectedDate = PreviewCells.today,
                cellHeight = 64.dp,
                quickMenu = null,
                onDayClick = {},
                onDayLongPress = {},
                onQuickToggle = { _, _ -> },
                onQuickMenuDismiss = {},
            )
        }
    }
}
