package dev.vmikk.eventtracker.ui.stats

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.stats.HeatDay
import dev.vmikk.eventtracker.ui.stats.charts.happenedByMonth
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** TalkBack semantics of the stats screens: cards, charts and steppers. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class StatsSemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun descriptions(): List<String> = composeRule.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription),
    ).fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.ContentDescription] }

    @Test
    fun `stats card reads as one clickable item`() {
        val card = StatsPreviewData.cards[1]
        composeRule.setContent {
            TrackerTheme(dynamicColor = false) { Surface { StatsCard(card, onClick = {}) } }
        }
        val matcher = SemanticsMatcher("card") {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()?.startsWith("Coffee") == true
        }
        composeRule.onNode(matcher).assertHasClickAction()
        // Children are cleared: only the card itself and its (separately described) chart remain in the merged tree.
        val unmergedTexts = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
            .fetchSemanticsNodes()
        assertTrue("texts leaked: $unmergedTexts", unmergedTexts.isEmpty())
    }

    @Test
    fun `period stepper buttons have labels`() {
        composeRule.setContent {
            TrackerTheme(dynamicColor = false) {
                Surface { PeriodStepper(StatsPreviewData.month, canGoNext = true, onPrevious = {}, onNext = {}) }
            }
        }
        composeRule.onNodeWithContentDescription(
            context.getString(R.string.stats_previous_period),
        ).assertHasClickAction()
        composeRule.onNodeWithContentDescription(context.getString(R.string.stats_next_period)).assertHasClickAction()
    }

    @Test
    fun `type stats charts describe their data`() {
        composeRule.setContent {
            TrackerTheme(dynamicColor = false) { TypeStatsContent(previewState(withData = true), TypeStatsActions()) }
        }
        val all = descriptions()
        assertTrue(all.toString(), all.any { it.matches(Regex(".+, December 2026: \\d+ of \\d+ days")) })
        assertTrue(all.toString(), all.any { it.startsWith("Days it happened by weekday") })
        val heatmap = all.single { it.startsWith("Year 2026") }
        assertTrue(heatmap, heatmap.contains("Happened by month: Jan"))
    }

    @Test
    fun `happened by month counts only happened days`() {
        val days = listOf(
            HeatDay(LocalDate.of(2026, 1, 1), EntryState.HAPPENED, 1, false),
            HeatDay(LocalDate.of(2026, 1, 2), EntryState.NOT_HAPPENED, 0, false),
            HeatDay(LocalDate.of(2026, 2, 1), EntryState.HAPPENED, 2, false),
            HeatDay(LocalDate.of(2026, 2, 2), EntryState.HAPPENED, 1, false),
        )
        assertEquals(listOf(Month.JANUARY to 1, Month.FEBRUARY to 2), happenedByMonth(days))
    }
}
