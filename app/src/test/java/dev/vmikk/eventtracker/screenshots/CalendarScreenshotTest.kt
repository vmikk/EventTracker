package dev.vmikk.eventtracker.screenshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.ui.calendar.CalendarActions
import dev.vmikk.eventtracker.ui.calendar.CalendarContent
import dev.vmikk.eventtracker.ui.calendar.DayCell
import dev.vmikk.eventtracker.ui.calendar.MarkerView
import dev.vmikk.eventtracker.ui.calendar.MonthGridView
import dev.vmikk.eventtracker.ui.calendar.PreviewCells
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots (cell heights scale with font scale, like production) of the calendar: day cell states (tall and minimum height), the month grid and the whole screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class CalendarScreenshotTest {
    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun calendar_day_cells() = shoot("calendar_day_cells") {
        FlowRow {
            PreviewCells.variants.forEach { (cell, selected) ->
                DayCell(cell, selected, 80.dp * LocalDensity.current.fontScale, {}, {}, Modifier.width(56.dp))
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun calendar_day_cells_short() = shoot("calendar_day_cells_short") {
        FlowRow {
            PreviewCells.variants.forEach { (cell, selected) ->
                DayCell(cell, selected, 56.dp * LocalDensity.current.fontScale, {}, {}, Modifier.width(56.dp))
            }
        }
    }

    @Test
    fun calendar_markers() = shoot("calendar_markers") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(16.dp, 24.dp).forEach { size ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewCells.variants.flatMap { it.first.markers }.distinct().forEach { MarkerView(it, size) }
                }
            }
        }
    }

    @Test
    fun calendar_month_grid() = shoot("calendar_month_grid") {
        Surface(color = MaterialTheme.colorScheme.background) {
            MonthGridView(
                month = PreviewCells.month,
                selectedDate = PreviewCells.today,
                cellHeight = 64.dp * LocalDensity.current.fontScale,
                quickMenu = null,
                onDayClick = {},
                onDayLongPress = {},
                onQuickToggle = { _, _ -> },
                onQuickMenuDismiss = {},
            )
        }
    }

    @Test
    fun calendar_screen_phone() = shoot("calendar_screen_phone") {
        CalendarContent(PreviewCells.state, CalendarActions())
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun calendar_screen_small_phone() = shoot("calendar_screen_small_phone") {
        CalendarContent(PreviewCells.state, CalendarActions())
    }
}
