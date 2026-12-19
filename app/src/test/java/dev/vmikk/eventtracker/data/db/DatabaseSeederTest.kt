package dev.vmikk.eventtracker.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.domain.model.ValueKind
import dev.vmikk.eventtracker.testing.fixedClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DatabaseSeederTest {
    @Test
    fun `new database contains the four default types in order`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clock = fixedClock()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addCallback(DatabaseSeeder(context, clock))
            .build()
        try {
            val types = db.eventTypeDao().observeAll(includeArchived = true).first()
            assertEquals(listOf("Workout", "Study", "Social", "Alcohol"), types.map { it.name })
            assertEquals(
                listOf(
                    "\uD83C\uDFCB\uFE0F",
                    "\uD83D\uDCDA",
                    "\uD83E\uDDD1\u200D\uD83E\uDD1D\u200D\uD83E\uDDD1",
                    "\uD83C\uDF77",
                ),
                types.map { it.emoji },
            )
            assertEquals(listOf(0, 1, 2, 3), types.map { it.sortOrder })
            assertEquals(4, types.map { it.color }.distinct().size)
            assertTrue(types.all { it.color in EventTypePalette.colors })
            assertTrue(types.all { it.valueKind == ValueKind.NONE && !it.archived && it.categoryId == null })
            assertTrue(types.all { it.createdAt == clock.millis() && it.updatedAt == clock.millis() })
            assertEquals(4, types.map { it.id }.distinct().size)
        } finally {
            db.close()
        }
    }
}
