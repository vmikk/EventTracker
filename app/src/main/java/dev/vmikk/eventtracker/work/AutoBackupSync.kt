package dev.vmikk.eventtracker.work

import dev.vmikk.eventtracker.di.ApplicationScope
import dev.vmikk.eventtracker.domain.backup.BackupScheduler
import dev.vmikk.eventtracker.domain.model.BackupFrequency
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * Keeps the WorkManager schedule in step with settings for the whole process lifetime (started from
 * `TrackerApplication.onCreate`): on every distinct (backupEnabled && any target configured, backupFrequency,
 * driveAccount != null) → `scheduler.apply(enabled, frequency, needsNetwork = driveAccount != null)`.
 */
@Singleton
class AutoBackupSync @Inject constructor(
    private val settings: SettingsRepository,
    private val scheduler: BackupScheduler,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private data class Schedule(val enabled: Boolean, val frequency: BackupFrequency, val needsNetwork: Boolean)

    fun start() {
        settings.settings
            .map {
                val drive = it.driveAccount != null
                Schedule(
                    enabled = it.backupEnabled && (drive || it.backupFolderUri != null),
                    frequency = it.backupFrequency,
                    needsNetwork = drive,
                )
            }
            .distinctUntilChanged()
            .onEach { scheduler.apply(it.enabled, it.frequency, it.needsNetwork) }
            .launchIn(scope)
    }
}
