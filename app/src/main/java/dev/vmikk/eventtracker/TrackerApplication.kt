package dev.vmikk.eventtracker

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import dev.vmikk.eventtracker.data.lock.ProcessAppLock
import dev.vmikk.eventtracker.tile.TileSync
import dev.vmikk.eventtracker.widget.WidgetSync
import dev.vmikk.eventtracker.work.AutoBackupSync
import dev.vmikk.eventtracker.work.reminder.ReminderSync
import javax.inject.Inject

/** Application class: Hilt entry point that also provides the WorkManager configuration. */
@HiltAndroidApp
class TrackerApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var autoBackupSync: AutoBackupSync

    @Inject lateinit var reminderSync: ReminderSync

    @Inject lateinit var widgetSync: WidgetSync

    @Inject lateinit var tileSync: TileSync

    @Inject lateinit var processAppLock: ProcessAppLock

    /** WorkManager is initialized on demand with Hilt's factory (the default initializer is removed in the manifest). */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        autoBackupSync.start()
        reminderSync.start()
        widgetSync.start()
        tileSync.start()
        processAppLock.start()
    }
}
