package dev.vmikk.eventtracker.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.vmikk.eventtracker.data.lock.BiometricAppLockAvailability
import dev.vmikk.eventtracker.data.lock.ProcessAppLock
import dev.vmikk.eventtracker.data.quicklog.DefaultQuickLogger
import dev.vmikk.eventtracker.data.widget.DataStoreWidgetConfigRepository
import dev.vmikk.eventtracker.domain.lock.AppLock
import dev.vmikk.eventtracker.domain.lock.AppLockAvailability
import dev.vmikk.eventtracker.domain.quicklog.QuickLogger
import dev.vmikk.eventtracker.domain.reminder.ReminderScheduler
import dev.vmikk.eventtracker.domain.widget.WidgetConfigRepository
import dev.vmikk.eventtracker.work.reminder.WorkManagerReminderScheduler
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/** M5: quick logging (widget / tile / reminder actions), reminders, app lock, per-widget type choice. */
@Module
@InstallIn(SingletonComponent::class)
abstract class EngagementModule {
    @Binds
    abstract fun quickLogger(impl: DefaultQuickLogger): QuickLogger

    @Binds
    abstract fun reminderScheduler(impl: WorkManagerReminderScheduler): ReminderScheduler

    @Binds
    @Singleton
    abstract fun appLock(impl: ProcessAppLock): AppLock

    @Binds
    abstract fun appLockAvailability(impl: BiometricAppLockAvailability): AppLockAvailability

    @Binds
    abstract fun widgetConfig(impl: DataStoreWidgetConfigRepository): WidgetConfigRepository

    companion object {
        @Provides
        @Singleton
        @WidgetConfigStore
        fun provideWidgetConfigDataStore(
            @ApplicationContext context: Context,
            @IoDispatcher io: CoroutineDispatcher,
        ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + io),
            produceFile = { context.preferencesDataStoreFile("widget_config") },
        )
    }
}
