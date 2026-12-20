package dev.vmikk.eventtracker.data.widget

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.vmikk.eventtracker.domain.widget.WidgetConfig
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreWidgetConfigRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.repository(file: File = tmp.newFile("widget.preferences_pb").also { it.delete() }) =
        DataStoreWidgetConfigRepository(
            PreferenceDataStoreFactory.create(
                scope = backgroundScope.let { it + UnconfinedTestDispatcher(testScheduler) },
                produceFile = { file },
            ),
        )

    @Test
    fun `unknown widget gets the defaults`() = runTest {
        assertEquals(WidgetConfig(), repository().observe(7).first())
    }

    @Test
    fun `config round-trips per widget, keeps order and drops duplicates`() = runTest {
        val repo = repository()
        repo.set(1, WidgetConfig(listOf("c", "a", "c", "b"), showText = false))
        repo.set(2, WidgetConfig(listOf("x")))

        assertEquals(WidgetConfig(listOf("c", "a", "b"), showText = false), repo.observe(1).first())
        assertEquals(WidgetConfig(listOf("x"), showText = true), repo.observe(2).first())
    }

    @Test
    fun `empty list means automatic, and text can be hidden in automatic mode too`() = runTest {
        val repo = repository()
        repo.set(1, WidgetConfig(listOf("a")))
        repo.set(1, WidgetConfig(emptyList(), showText = false))
        assertEquals(WidgetConfig(null, showText = false), repo.observe(1).first())

        repo.set(1, WidgetConfig())
        assertEquals(WidgetConfig(), repo.observe(1).first())
    }

    @Test
    fun `remove forgets only the given widgets`() = runTest {
        val repo = repository()
        repo.set(1, WidgetConfig(listOf("a"), showText = false))
        repo.set(2, WidgetConfig(listOf("b")))
        repo.set(3, WidgetConfig(listOf("c")))

        repo.remove(listOf(1, 3))

        assertEquals(WidgetConfig(), repo.observe(1).first())
        assertEquals(WidgetConfig(listOf("b")), repo.observe(2).first())
        assertEquals(WidgetConfig(), repo.observe(3).first())
    }
}
