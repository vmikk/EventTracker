package dev.vmikk.eventtracker.screenshots

import androidx.compose.runtime.Composable
import dev.vmikk.eventtracker.ui.calendar.CalendarActions
import dev.vmikk.eventtracker.ui.calendar.CalendarContent
import dev.vmikk.eventtracker.ui.calendar.PreviewCells
import dev.vmikk.eventtracker.ui.day.DayPreviewData
import dev.vmikk.eventtracker.ui.day.DaySheetActions
import dev.vmikk.eventtracker.ui.day.DaySheetContent
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Two-pane calendar (month grid + inline day pane) on landscape phone and tablet windows. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CalendarTwoPaneScreenshotTest {
    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun phoneLandscape() = shoot(
        "calendar_two_pane_phone",
        variants = listOf(ShotVariant.LIGHT, ShotVariant.DARK),
    ) { TwoPane() }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun tabletLandscape() = shoot("calendar_two_pane_tablet") { TwoPane() }

    @Composable
    private fun TwoPane() {
        CalendarContent(PreviewCells.state, actions = CalendarActions()) { modifier ->
            DaySheetContent(DayPreviewData.populated, DaySheetActions(), modifier)
        }
    }
}
