package dev.vmikk.eventtracker.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.data.prefs.DataStoreSettingsRepository
import dev.vmikk.eventtracker.data.repo.RoomCustomEntryRepository
import dev.vmikk.eventtracker.data.repo.RoomDayEntryRepository
import dev.vmikk.eventtracker.data.repo.RoomEventTypeRepository
import dev.vmikk.eventtracker.domain.repository.CustomEntryRepository
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME).build()

    @Provides
    @Singleton
    fun provideSettingsDataStore(
        @ApplicationContext context: Context,
        @IoDispatcher io: CoroutineDispatcher,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(SupervisorJob() + io),
        produceFile = { context.preferencesDataStoreFile("settings") },
    )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    abstract fun bindEventTypeRepository(impl: RoomEventTypeRepository): EventTypeRepository

    @Binds
    abstract fun bindDayEntryRepository(impl: RoomDayEntryRepository): DayEntryRepository

    @Binds
    abstract fun bindCustomEntryRepository(impl: RoomCustomEntryRepository): CustomEntryRepository
}
