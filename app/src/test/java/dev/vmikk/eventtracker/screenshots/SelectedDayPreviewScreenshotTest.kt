package dev.vmikk.eventtracker.screenshots

import dev.vmikk.eventtracker.ui.calendar.PreviewCells
import dev.vmikk.eventtracker.ui.calendar.SelectedDayPreview
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Reference test for the screenshot conventions in [shoot]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SelectedDayPreviewScreenshotTest {
    @Test
    fun selectedDayPreview() = shoot("calendar_selected_day_preview") {
        SelectedDayPreview(PreviewCells.preview)
    }
}
