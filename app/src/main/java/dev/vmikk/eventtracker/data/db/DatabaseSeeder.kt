package dev.vmikk.eventtracker.data.db

import android.content.Context
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import java.time.Clock
import java.util.UUID

/** Inserts the default event types when the database file is first created. */
class DatabaseSeeder(
    private val context: Context,
    private val clock: Clock,
) : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        seed(db)
    }

    /** Inserts the default types (sort order 0..3). Enums are stored as their names, like Room does. */
    fun seed(db: SupportSQLiteDatabase) {
        val now = clock.millis()
        val defaults = listOf(
            Triple(R.string.seed_type_workout, "\uD83C\uDFCB\uFE0F", EventTypePalette.colors[9]), // green
            Triple(R.string.seed_type_study, "\uD83D\uDCDA", EventTypePalette.colors[5]), // blue
            Triple(
                R.string.seed_type_social,
                "\uD83E\uDDD1\u200D\uD83E\uDD1D\u200D\uD83E\uDDD1",
                EventTypePalette.colors[13],
            ), // amber
            Triple(R.string.seed_type_alcohol, "\uD83C\uDF77", EventTypePalette.colors[3]), // deep purple
        )
        defaults.forEachIndexed { index, (nameRes, emoji, color) ->
            db.execSQL(
                "INSERT INTO event_type (id, name, emoji, color, category_id, value_kind, value_unit, " +
                    "sort_order, archived, created_at, updated_at) VALUES (?, ?, ?, ?, NULL, 'NONE', NULL, ?, 0, ?, ?)",
                arrayOf<Any?>(UUID.randomUUID().toString(), context.getString(nameRes), emoji, color, index, now, now),
            )
        }
    }
}
