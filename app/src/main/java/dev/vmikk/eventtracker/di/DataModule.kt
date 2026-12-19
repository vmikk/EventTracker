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
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.data.db.DatabaseSeeder
import dev.vmikk.eventtracker.data.db.dao.CategoryDao
import dev.vmikk.eventtracker.data.db.dao.CustomEntryDao
import dev.vmikk.eventtracker.data.db.dao.DayEntryDao
import dev.vmikk.eventtracker.data.db.dao.EntryValueDao
import dev.vmikk.eventtracker.data.db.dao.EventTypeDao
import dev.vmikk.eventtracker.data.db.dao.PropertyDao
import dev.vmikk.eventtracker.data.db.migration.Migration1To2
import dev.vmikk.eventtracker.data.prefs.DataStoreSettingsRepository
import dev.vmikk.eventtracker.data.repo.RoomCustomEntryRepository
import dev.vmikk.eventtracker.data.repo.RoomDayEntryRepository
import dev.vmikk.eventtracker.data.repo.RoomEventTypeRepository
import dev.vmikk.eventtracker.domain.repository.CustomEntryRepository
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import java.time.Clock
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context, clock: Clock): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addCallback(DatabaseSeeder(context, clock))
            .addMigrations(
                Migration1To2(
                    numberName = context.getString(R.string.migration_property_number),
                    durationName = context.getString(R.string.migration_property_duration),
                ),
            )
            .build()

    @Provides
    fun provideEventTypeDao(db: AppDatabase): EventTypeDao = db.eventTypeDao()

    @Provides
    fun provideCategoryDao(db: AppDatabase): CategoryDao = db.categoryDao()

    @Provides
    fun provideDayEntryDao(db: AppDatabase): DayEntryDao = db.dayEntryDao()

    @Provides
    fun provideCustomEntryDao(db: AppDatabase): CustomEntryDao = db.customEntryDao()

    @Provides
    fun providePropertyDao(db: AppDatabase): PropertyDao = db.propertyDao()

    @Provides
    fun provideEntryValueDao(db: AppDatabase): EntryValueDao = db.entryValueDao()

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
