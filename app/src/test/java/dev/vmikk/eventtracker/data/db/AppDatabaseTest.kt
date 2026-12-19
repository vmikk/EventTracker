package dev.vmikk.eventtracker.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Smoke test: schema v1 opens and creates the expected tables. DAO tests arrive with the DAOs (M1). */
@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {
    @Test
    fun `schema v1 creates all tables`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        try {
            val tables = db.openHelper.readableDatabase
                .query(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'android_%' " +
                        "AND name NOT LIKE 'sqlite_%' AND name != 'room_master_table' ORDER BY name",
                )
                .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
            assertEquals(listOf("category", "custom_entry", "day_entry", "event_type"), tables)
        } finally {
            db.close()
        }
    }
}
