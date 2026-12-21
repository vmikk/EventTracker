package dev.vmikk.eventtracker.ui.calendar

import android.content.Context
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** TalkBack semantics and font-scale fitting of the calendar day cell and grid. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class CalendarSemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun setDayCell(cell: DayCellUi, selected: Boolean = false, fontScale: Float = 1f, height: Float = 80f) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                TrackerTheme(dynamicColor = false) {
                    Surface {
                        DayCell(cell, selected, height.dp * fontScale, {}, {}, Modifier.width(58.dp))
                    }
                }
            }
        }
    }

    private fun dayNode() = composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))

    @Test
    fun `day cell is one node with date, today, selected and entries with states`() {
        setDayCell(PreviewCells.notHappened, selected = true)
        val description = dayNode().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        assertTrue(description, description.startsWith("Tuesday, 15 December") || description.contains("15"))
        assertTrue(description, description.contains("selected"))
        assertTrue(description, description.contains("Workout didn't happen"))
        assertTrue(description, description.contains("Alcohol didn't happen"))
        assertEquals(true, dayNode().fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected))
    }

    @Test
    fun `today cell announces today`() {
        setDayCell(PreviewCells.todayCell)
        val description = dayNode().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        assertTrue(description, description.contains("today"))
        assertTrue(description, description.contains("Workout happened"))
    }

    @Test
    fun `day cell has Open day click label, long click label and quick actions custom action`() {
        setDayCell(PreviewCells.overflow)
        val config = dayNode().fetchSemanticsNode().config
        assertEquals(context.getString(R.string.calendar_open_day), config[SemanticsActions.OnClick].label)
        assertEquals(context.getString(R.string.calendar_quick_actions), config[SemanticsActions.OnLongClick].label)
        val actions = config[SemanticsActions.CustomActions].map { it.label }
        assertEquals(listOf(context.getString(R.string.calendar_quick_actions)), actions)
        val description = config[SemanticsProperties.ContentDescription].single()
        assertTrue(description, description.contains("4 more entries"))
    }

    @Test
    fun `entries hidden behind the badge are still read by name`() {
        val hidden = listOf(MarkerUi.Custom("h1", "Dentist"), MarkerUi.Custom("h2", "Flight"))
        setDayCell(PreviewCells.todayCell.copy(overflowCount = 2, hiddenMarkers = hidden))
        val description = dayNode().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        assertTrue(description, description.contains("Workout happened, Dentist, Flight"))
        assertFalse(description, description.contains("more"))
    }

    @Test
    fun `overflow badge stays visible inside the cell at 200 percent font`() {
        // Regression: at 200 % the badge wrapped below the visible area and "+N" disappeared.
        setDayCell(PreviewCells.overflow, fontScale = 2f, height = 56f)
        val badge = composeRule.onNode(
            SemanticsMatcher("overflow badge") {
                it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text.matches(Regex("""\+\d+""")) } ==
                    true
            },
            useUnmergedTree = true,
        )
        badge.assertIsDisplayed()
        val cell = dayNode().getBoundsInRoot()
        val bounds = badge.getBoundsInRoot()
        assertTrue("badge $bounds inside cell $cell", bounds.bottom <= cell.bottom && bounds.top >= cell.top)
    }

    @Test
    fun `selected today day keeps the number inside the cell at 200 percent font`() {
        setDayCell(PreviewCells.todayCell, selected = true, fontScale = 2f, height = 56f)
        val cell = dayNode().getBoundsInRoot()
        val number = composeRule.onNodeWithText("17", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("number $number cell $cell", number.left >= cell.left && number.right <= cell.right)
    }

    @Test
    fun `month title is a polite live region heading`() {
        composeRule.setContent {
            TrackerTheme(dynamicColor = false) { CalendarContent(PreviewCells.state, CalendarActions()) }
        }
        val node = composeRule.onNodeWithText("December 2026").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, node.config[SemanticsProperties.LiveRegion])
        assertNotNull(node.config.getOrNull(SemanticsProperties.Heading))
    }

    @Test
    fun `weekday header is readable with full day names`() {
        composeRule.setContent {
            TrackerTheme(dynamicColor = false) { CalendarContent(PreviewCells.state, CalendarActions()) }
        }
        composeRule.onNode(
            SemanticsMatcher("Monday header") {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Monday") == true &&
                    it.config.getOrNull(SemanticsProperties.Text) != null
            },
        ).assertIsDisplayed()
    }
}
