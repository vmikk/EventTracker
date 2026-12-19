package dev.vmikk.eventtracker.data.repo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.testing.fixedClock
import java.time.Clock

/** In-memory database plus the three repositories wired like Hilt does, sharing one fixed [clock]. */
class TestDb(val clock: Clock = fixedClock()) {
    val db: AppDatabase = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        AppDatabase::class.java,
    ).build()
    val eventTypes = RoomEventTypeRepository(
        db,
        db.eventTypeDao(),
        db.categoryDao(),
        db.dayEntryDao(),
        db.propertyDao(),
        clock,
    )
    val dayEntries = RoomDayEntryRepository(db, db.dayEntryDao(), db.entryValueDao(), db.propertyDao(), clock)
    val customEntries = RoomCustomEntryRepository(db, db.customEntryDao(), db.eventTypeDao(), db.dayEntryDao(), clock)

    fun close() = db.close()
}
