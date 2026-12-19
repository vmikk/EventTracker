package dev.vmikk.eventtracker.data.repo

import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.domain.model.AddCustomEntryResult
import dev.vmikk.eventtracker.domain.model.ConvertCustomEntryResult
import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.repository.CustomEntryRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/** SKELETON (T1.1) — implementation is T1.2. Room-backed [CustomEntryRepository]. */
@Singleton
class RoomCustomEntryRepository @Inject constructor(
    private val db: AppDatabase,
) : CustomEntryRepository {
    override fun observeRange(fromEpochDay: Long, toEpochDay: Long): Flow<List<CustomEntry>> = TODO("T1.2")

    override fun observeDay(epochDay: Long): Flow<List<CustomEntry>> = TODO("T1.2")

    override suspend fun add(epochDay: Long, text: String, note: String?): AddCustomEntryResult = TODO("T1.2")

    override suspend fun delete(id: String): CustomEntry? = TODO("T1.2")

    override suspend fun restore(entry: CustomEntry) = TODO("T1.2")

    override suspend fun updateNote(id: String, note: String?) = TODO("T1.2")

    override suspend fun suggestions(query: String, limit: Int): List<String> = TODO("T1.2")

    override suspend fun convertToEventType(id: String): ConvertCustomEntryResult = TODO("T1.2")
}
