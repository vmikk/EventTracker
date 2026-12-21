package dev.vmikk.eventtracker.ui.types

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** TalkBack semantics of the event-type screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class TypesSemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `every colour swatch has a name and the selected one is selected`() {
        val names = context.resources.getStringArray(R.array.types_color_names)
        assertEquals(EventTypePalette.colors.size, names.size)
        composeRule.setContent {
            TrackerTheme(dynamicColor = false) {
                Surface { ColorPicker(EventTypePalette.colors[5], {}, {}) }
            }
        }
        names.forEach { composeRule.onNodeWithContentDescription(it).assertHasClickAction() }
        composeRule.onNodeWithContentDescription(names[5]).assertIsSelected()
        composeRule.onNodeWithContentDescription(context.getString(R.string.types_color_custom)).assertHasClickAction()
    }

    @Test
    fun `custom colour swatch is selected for a colour outside the palette`() {
        composeRule.setContent {
            TrackerTheme(dynamicColor = false) { Surface { ColorPicker(0xFF123456.toInt(), {}, {}) } }
        }
        composeRule.onNodeWithContentDescription(context.getString(R.string.types_color_custom)).assertIsSelected()
    }

    @Test
    fun `add event type button label is exposed (the extended fab clears its text semantics)`() {
        composeRule.setContent {
            TrackerTheme(dynamicColor = false) {
                EventTypesContent(
                    state = EventTypesUiState(isLoading = false),
                    onBack = {}, onAddType = {}, onEditType = {}, onMove = { _, _ -> }, onMoveFinished = {},
                    onArchive = {}, onUnarchive = {}, onRequestDelete = {}, onConfirmDelete = {},
                    onDismissDelete = {}, onMessageShown = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription(context.getString(R.string.types_add)).assertHasClickAction()
    }

    @Test
    fun `rows offer move up and down custom actions that move the type`() {
        val moves = mutableListOf<Pair<Int, Int>>()
        var finished = 0
        val state = EventTypesUiState(
            isLoading = false,
            active = listOf("a", "b", "c").map { EventTypeRowUi(previewType(it, "Type $it", "🏃"), null) },
        )
        composeRule.setContent {
            TrackerTheme(dynamicColor = false) {
                EventTypesContent(
                    state = state,
                    onBack = {}, onAddType = {}, onEditType = {},
                    onMove = { from, to -> moves += from to to },
                    onMoveFinished = { finished++ },
                    onArchive = {}, onUnarchive = {}, onRequestDelete = {}, onConfirmDelete = {},
                    onDismissDelete = {}, onMessageShown = {},
                )
            }
        }
        fun labels(name: String) = composeRule
            .onNode(androidx.compose.ui.test.hasText(name) and androidx.compose.ui.test.hasClickAction())
            .fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions)?.map { it.label }
        val up = context.getString(R.string.types_move_up)
        val down = context.getString(R.string.types_move_down)
        assertEquals(listOf(down), labels("Type a"))
        assertEquals(listOf(up, down), labels("Type b"))
        assertEquals(listOf(up), labels("Type c"))
        val middle = composeRule.onNode(
            androidx.compose.ui.test.hasText("Type b") and androidx.compose.ui.test.hasClickAction(),
        )
        val action = middle.fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == down }
        assertEquals(true, composeRule.runOnUiThread { action.action() })
        assertEquals(listOf(1 to 2), moves)
        assertEquals(1, finished)
        assertNotNull(SemanticsProperties.ContentDescription)
    }
}
