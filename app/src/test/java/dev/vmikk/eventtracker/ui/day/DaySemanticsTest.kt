package dev.vmikk.eventtracker.ui.day

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** TalkBack semantics of the day sheet: the chip must expose click + long click with labels and its state. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class DaySemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun chipNode(state: EntryState?, onClick: () -> Unit = {}, onLongClick: () -> Unit = {}) {
        composeRule.setContent {
            TrackerTheme(dynamicColor = false) {
                Surface { DayChip(DayChipUi(DayPreviewData.workout, state), onClick, onLongClick) }
            }
        }
    }

    @Test
    fun `chip exposes click and long click with labels and state description`() {
        var clicks = 0
        var longClicks = 0
        chipNode(EntryState.NOT_HAPPENED, { clicks++ }, { longClicks++ })
        val node = composeRule.onNodeWithContentDescription("Workout: didn't happen")
        node.assertHasClickAction()
        val config = node.fetchSemanticsNode().config
        assertEquals(context.getString(R.string.day_chip_change_state), config[SemanticsActions.OnClick].label)
        assertEquals(context.getString(R.string.day_chip_edit_details), config[SemanticsActions.OnLongClick].label)
        assertEquals("didn't happen", config[SemanticsProperties.StateDescription])
        node.performClick()
        node.performSemanticsAction(SemanticsActions.OnLongClick)
        assertEquals(1, clicks)
        assertEquals(1, longClicks)
    }

    @Test
    fun `unset chip is announced as not set and is a single node`() {
        chipNode(null)
        val matcher = SemanticsMatcher("chip") {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() == "Workout: not set"
        }
        composeRule.onNode(matcher).assertHasClickAction()
        assertTrue(composeRule.onAllNodes(matcher).fetchSemanticsNodes().size == 1)
    }

    @Test
    fun `sheet header exposes previous, next and manage buttons and a heading`() {
        composeRule.setContent {
            TrackerTheme(dynamicColor = false) {
                Surface { DaySheetContent(DayPreviewData.populated, DaySheetActions()) }
            }
        }
        composeRule.onNodeWithContentDescription(context.getString(R.string.day_previous)).assertHasClickAction()
        composeRule.onNodeWithContentDescription(context.getString(R.string.day_next)).assertHasClickAction()
        composeRule.onNodeWithContentDescription(context.getString(R.string.day_manage_types)).assertHasClickAction()
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertExists()
    }
}
