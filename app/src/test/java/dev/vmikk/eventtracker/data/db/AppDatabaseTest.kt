package dev.vmikk.eventtracker.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Smoke test: the current schema opens and creates the expected tables. */
@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {
    @Test
    fun `schema creates all tables`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        try {
            val tables = db.openHelper.readableDatabase
                .query(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'android_%' " +
                        "AND name NOT LIKE 'sqlite_%' AND name != 'room_master_table' ORDER BY name",
                )
                .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
            assertEquals(
                listOf(
                    "category",
                    "custom_entry",
                    "day_entry",
                    "entry_choice",
                    "entry_value",
                    "event_property",
                    "event_type",
                    "property_option",
                ),
                tables,
            )
        } finally {
            db.close()
        }
    }
}
