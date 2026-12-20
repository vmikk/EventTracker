package dev.vmikk.eventtracker.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.vmikk.eventtracker.data.lock.BiometricAppLockAvailability
import dev.vmikk.eventtracker.data.lock.ProcessAppLock
import dev.vmikk.eventtracker.data.quicklog.DefaultQuickLogger
import dev.vmikk.eventtracker.domain.lock.AppLock
import dev.vmikk.eventtracker.domain.lock.AppLockAvailability
import dev.vmikk.eventtracker.domain.quicklog.QuickLogger
import dev.vmikk.eventtracker.domain.reminder.ReminderScheduler
import dev.vmikk.eventtracker.work.reminder.WorkManagerReminderScheduler
import javax.inject.Singleton

/** M5: quick logging (widget / tile / reminder actions), reminders, app lock. */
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
}
