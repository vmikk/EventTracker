package dev.vmikk.eventtracker.data.widget

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun `unknown widget is automatic`() = runTest {
        assertNull(repository().observeTypeIds(7).first())
    }

    @Test
    fun `choice round-trips per widget, keeps order and drops duplicates`() = runTest {
        val repo = repository()
        repo.setTypeIds(1, listOf("c", "a", "c", "b"))
        repo.setTypeIds(2, listOf("x"))

        assertEquals(listOf("c", "a", "b"), repo.observeTypeIds(1).first())
        assertEquals(listOf("x"), repo.observeTypeIds(2).first())
    }

    @Test
    fun `null or empty means automatic`() = runTest {
        val repo = repository()
        repo.setTypeIds(1, listOf("a"))
        repo.setTypeIds(1, emptyList())
        assertNull(repo.observeTypeIds(1).first())

        repo.setTypeIds(1, listOf("a"))
        repo.setTypeIds(1, null)
        assertNull(repo.observeTypeIds(1).first())
    }

    @Test
    fun `remove forgets only the given widgets`() = runTest {
        val repo = repository()
        repo.setTypeIds(1, listOf("a"))
        repo.setTypeIds(2, listOf("b"))
        repo.setTypeIds(3, listOf("c"))

        repo.remove(listOf(1, 3))

        assertNull(repo.observeTypeIds(1).first())
        assertEquals(listOf("b"), repo.observeTypeIds(2).first())
        assertNull(repo.observeTypeIds(3).first())
    }
}
