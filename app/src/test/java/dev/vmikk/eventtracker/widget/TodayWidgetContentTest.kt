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

    private val medium = DpSize(180.dp, 120.dp)
    private val compact = DpSize(110.dp, 60.dp)

    private fun layout(size: DpSize, showText: Boolean = true) = WidgetLayout.forSize(size, showText)

    private fun state(types: List<QuickType>?) = TodayWidgetState.from(day, types, formatter, FakeWidgetText)

    @Test
    fun `header and chips are shown with descriptions and a cycle action`() = runGlanceAppWidgetUnitTest {
        val run = store.addType("Run", emoji = "🏃")
        val read = store.addType("Read")
        setAppWidgetSize(medium)
        provideComposable {
            TodayWidgetContent(
                state(listOf(QuickType(run, EntryState.HAPPENED), QuickType(read, EntryState.NOT_HAPPENED))),
                layout(medium),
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
    fun `icons only hides the date and names but keeps markers, descriptions and actions`() =
        runGlanceAppWidgetUnitTest {
            val run = store.addType("Run", emoji = "🏃")
            val read = store.addType("Read")
            setAppWidgetSize(medium)
            provideComposable {
                TodayWidgetContent(
                    TodayWidgetState.from(
                        day,
                        listOf(QuickType(run, EntryState.HAPPENED), QuickType(read, null)),
                        formatter,
                        FakeWidgetText,
                        showText = false,
                    ),
                    layout(medium, showText = false),
                )
            }

            onNode(hasText("Sun 20 Dec")).assertDoesNotExist()
            onNode(hasText("Run")).assertDoesNotExist()
            onNode(hasText("Read")).assertDoesNotExist()
            onNode(hasText("🏃")).assertExists()
            onNode(hasText("✓")).assertExists()
            onNode(hasContentDescription("Run: happened"))
                .assert(hasRunCallbackClickAction<CycleTypeAction>(CycleParams.of(run.id, day.toEpochDay())))
            onNode(hasContentDescription("Read: not logged")).assertExists()
        }

    @Test
    fun `small one-row widget shows two chips and no header`() = runGlanceAppWidgetUnitTest {
        val types = (1..4).map { QuickType(store.addType("T$it"), null) }
        setAppWidgetSize(compact)
        provideComposable { TodayWidgetContent(state(types), layout(compact)) }

        onNode(hasText("T1")).assertExists()
        onNode(hasText("T2")).assertExists()
        onNode(hasText("T3")).assertDoesNotExist()
        onNode(hasText("Sun 20 Dec")).assertDoesNotExist()
    }

    @Test
    fun `wide one-row widget shows more icons`() = runGlanceAppWidgetUnitTest {
        val types = (1..8).map { QuickType(store.addType("T$it", emoji = "e$it"), null) }
        val wide = DpSize(320.dp, 60.dp)
        setAppWidgetSize(wide)
        provideComposable {
            TodayWidgetContent(
                TodayWidgetState.from(day, types, formatter, FakeWidgetText, showText = false),
                layout(wide, showText = false),
            )
        }

        (1..7).forEach { onNode(hasText("e$it")).assertExists() }
        onNode(hasText("e8")).assertDoesNotExist()
    }

    @Test
    fun `empty state explains what to do`() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(medium)
        provideComposable { TodayWidgetContent(state(emptyList()), layout(medium)) }

        onNode(hasText("Add event types in the app")).assertExists()
        onNode(hasText("Sun 20 Dec")).assertExists()
    }
}
