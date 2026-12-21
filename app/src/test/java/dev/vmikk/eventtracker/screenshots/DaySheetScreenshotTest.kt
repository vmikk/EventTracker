package dev.vmikk.eventtracker.screenshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.ui.day.CustomEntryInput
import dev.vmikk.eventtracker.ui.day.CustomEntryRow
import dev.vmikk.eventtracker.ui.day.DayChip
import dev.vmikk.eventtracker.ui.day.DayChipUi
import dev.vmikk.eventtracker.ui.day.DayPreviewData
import dev.vmikk.eventtracker.ui.day.DaySheetActions
import dev.vmikk.eventtracker.ui.day.DaySheetContent
import dev.vmikk.eventtracker.ui.day.DaySheetUiState
import dev.vmikk.eventtracker.ui.day.EntryDetailDialog
import dev.vmikk.eventtracker.ui.day.EntryDetailUi
import dev.vmikk.eventtracker.ui.day.ValuePromptUi
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of the day sheet: its states, chips in every state, custom entries and the entry detail dialog. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class DaySheetScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun day_sheet_loading() {
        // The spinner animates forever, which hangs captureRoboImage(content); freeze the clock instead.
        composeRule.mainClock.autoAdvance = false
        var variant by mutableStateOf(ShotVariant.LIGHT)
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, variant.fontScale)) {
                TrackerTheme(themeMode = variant.themeMode, dynamicColor = false) {
                    Surface { DaySheetContent(DaySheetUiState(date = DayPreviewData.date), DaySheetActions()) }
                }
            }
        }
        ShotVariant.entries.forEach {
            variant = it
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.onRoot().captureRoboImage("src/test/screenshots/day_sheet_loading_${it.suffix}.png")
        }
    }

    @Test
    fun day_sheet_no_types() = shoot("day_sheet_no_types") {
        DaySheetContent(DaySheetUiState(date = DayPreviewData.date, isLoading = false), DaySheetActions())
    }

    @Test
    fun day_sheet_populated() = shoot("day_sheet_populated") {
        DaySheetContent(DayPreviewData.populated, DaySheetActions())
    }

    @Test
    fun day_sheet_value_prompt() = shoot("day_sheet_value_prompt") {
        DaySheetContent(
            DayPreviewData.populated.copy(valuePrompt = ValuePromptUi(DayPreviewData.run, emptyMap())),
            DaySheetActions(),
        )
    }

    @Test
    fun day_chips() = shoot("day_chips") {
        val longType = EventType(
            id = "long",
            name = "A very long event type name that must ellipsize or wrap nicely",
            emoji = "📚",
            color = EventTypePalette.colorFor(3),
            categoryId = null,
            sortOrder = 0,
            archived = false,
            createdAt = 0,
            updatedAt = 0,
            properties = listOf(
                EventProperty("p", "long", "Pages", PropertyKind.NUMBER, unit = "pp", sortOrder = 0),
            ),
        )
        val chips = listOf(
            DayChipUi(DayPreviewData.coffee, null),
            DayChipUi(DayPreviewData.workout, EntryState.HAPPENED),
            DayChipUi(DayPreviewData.workout, EntryState.NOT_HAPPENED),
            DayChipUi(DayPreviewData.coffee, EntryState.HAPPENED, count = 3),
            DayChipUi(
                DayPreviewData.runFull,
                EntryState.HAPPENED,
                count = 2,
                values = DayPreviewData.runValues,
            ),
            DayChipUi(DayPreviewData.reading, EntryState.HAPPENED, note = "Finished the chapter on testing"),
            DayChipUi(longType, EntryState.HAPPENED, count = 2, note = "Long name with a note"),
        )
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach { DayChip(it, onClick = {}, onLongClick = {}) }
        }
    }

    @Test
    fun day_custom_entries() = shoot("day_custom_entries") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CustomEntryInput("De", listOf("Desk cleanup", "Dentist follow-up"), {}, {}, {})
            DayPreviewData.customEntries.forEach { CustomEntryRow(it, onDelete = {}, onConvert = {}) }
        }
    }

    @Test
    fun day_entry_detail() = shoot("day_entry_detail") {
        EntryDetailDialog(
            editor = EntryDetailUi(
                DayPreviewData.runFull,
                EntryState.HAPPENED,
                2,
                DayPreviewData.runValues,
                "Morning loop",
            ),
            onSave = { _, _, _, _ -> },
            onDismiss = {},
        )
    }
}
