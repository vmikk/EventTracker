package dev.vmikk.eventtracker.screenshots

import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.ui.types.CategoryOptionUi
import dev.vmikk.eventtracker.ui.types.EventTypeEditContent
import dev.vmikk.eventtracker.ui.types.EventTypeEditUiState
import dev.vmikk.eventtracker.ui.types.EventTypeRowUi
import dev.vmikk.eventtracker.ui.types.EventTypesContent
import dev.vmikk.eventtracker.ui.types.EventTypesUiState
import dev.vmikk.eventtracker.ui.types.PropertyActions
import dev.vmikk.eventtracker.ui.types.previewType
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of the event-type list (emoji and letter-dot types, archived section) and the edit screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class TypesScreenshotTest {
    @Test
    fun types_list() = shoot("types_list") {
        val distance = EventProperty("p1", "1", "Distance", PropertyKind.NUMBER, unit = "km", sortOrder = 0)
        EventTypesContent(
            state = EventTypesUiState(
                isLoading = false,
                active = listOf(
                    EventTypeRowUi(previewType("1", "Running", "🏃", listOf(distance)), "Fitness"),
                    EventTypeRowUi(previewType("2", "Reading", "📚"), null),
                    EventTypeRowUi(previewType("3", "Meditation"), "Wellbeing"),
                ),
                archived = listOf(EventTypeRowUi(previewType("4", "Swimming", "🏊", archived = true), "Fitness")),
            ),
            onBack = {},
            onAddType = {},
            onEditType = {},
            onMove = { _, _ -> },
            onMoveFinished = {},
            onArchive = {},
            onUnarchive = {},
            onRequestDelete = {},
            onConfirmDelete = {},
            onDismissDelete = {},
            onMessageShown = {},
        )
    }

    @Test
    fun types_edit() = shoot("types_edit") {
        EventTypeEditContent(
            state = EventTypeEditUiState(
                isLoading = false,
                isNew = false,
                name = "Running",
                color = 0xFF1E88E5.toInt(),
                categoryId = "c1",
                categories = listOf(CategoryOptionUi("c1", "Fitness"), CategoryOptionUi("c2", "Wellbeing")),
            ),
            onBack = {},
            onNameChange = {},
            onEmojiChange = {},
            onColorChange = {},
            onCategoryChange = {},
            onCreateCategory = {},
            onSave = {},
            propertyActions = PropertyActions(),
        )
    }
}
