package dev.vmikk.eventtracker.screenshots

import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.vmikk.eventtracker.domain.export.ExportFormat
import dev.vmikk.eventtracker.ui.export.ExportActions
import dev.vmikk.eventtracker.ui.export.ExportContent
import dev.vmikk.eventtracker.ui.export.ExportUiState
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of the export screen: default (all time) and a custom range. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ExportScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 19)

    @Test
    fun export_default() = shoot("export_default") {
        ExportContent(ExportUiState(today = today), ExportActions.None)
    }

    @Test
    fun export_custom_range() = shoot("export_custom_range") {
        ExportContent(
            ExportUiState(
                format = ExportFormat.CSV_LONG,
                range = LocalDate.of(2026, 1, 1)..LocalDate.of(2026, 6, 30),
                today = today,
            ),
            ExportActions.None,
        )
    }
}
