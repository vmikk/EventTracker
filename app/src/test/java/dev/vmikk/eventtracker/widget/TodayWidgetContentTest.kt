package dev.vmikk.eventtracker.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.hasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasText
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.quicklog.QuickType
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TodayWidgetContentTest {
    private val day = LocalDate.of(2026, 12, 20)
    private val formatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    private val store = FakeTrackerStore()

    private fun state(types: List<QuickType>?) = TodayWidgetState.from(day, types, formatter, FakeWidgetText)

    @Test
    fun `header and chips are shown with descriptions and a cycle action`() = runGlanceAppWidgetUnitTest {
        val run = store.addType("Run", emoji = "🏃")
        val read = store.addType("Read")
        setAppWidgetSize(WidgetSizeBucket.MEDIUM.size)
        provideComposable {
            TodayWidgetContent(
                state(listOf(QuickType(run, EntryState.HAPPENED), QuickType(read, EntryState.NOT_HAPPENED))),
                WidgetSizeBucket.MEDIUM,
            )
        }

        onNode(hasText("Sun 20 Dec")).assertExists()
        onNode(hasText("Run")).assertExists()
        onNode(hasText("Read")).assertExists()
        onNode(hasText("✓")).assertExists()
        onNode(hasText("✕")).assertExists()
        onNode(hasContentDescription("Run: happened"))
            .assert(hasRunCallbackClickAction<CycleTypeAction>(CycleParams.of(run.id, day.toEpochDay())))
        onNode(hasContentDescription("Read: didn't happen"))
            .assert(hasRunCallbackClickAction<CycleTypeAction>(CycleParams.of(read.id, day.toEpochDay())))
    }

    @Test
    fun `compact bucket shows two chips and no header`() = runGlanceAppWidgetUnitTest {
        val types = (1..4).map { QuickType(store.addType("T$it"), null) }
        setAppWidgetSize(DpSize(110.dp, 40.dp))
        provideComposable { TodayWidgetContent(state(types), WidgetSizeBucket.COMPACT) }

        onNode(hasText("T1")).assertExists()
        onNode(hasText("T2")).assertExists()
        onNode(hasText("T3")).assertDoesNotExist()
        onNode(hasText("Sun 20 Dec")).assertDoesNotExist()
    }

    @Test
    fun `empty state explains what to do`() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(WidgetSizeBucket.MEDIUM.size)
        provideComposable { TodayWidgetContent(state(emptyList()), WidgetSizeBucket.MEDIUM) }

        onNode(hasText("Add event types in the app")).assertExists()
        onNode(hasText("Sun 20 Dec")).assertExists()
    }
}
