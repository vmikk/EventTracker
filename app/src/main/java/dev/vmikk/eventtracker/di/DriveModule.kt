package dev.vmikk.eventtracker.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.vmikk.eventtracker.data.backup.DefaultBackupRunner
import dev.vmikk.eventtracker.data.drive.AndroidDeviceInfo
import dev.vmikk.eventtracker.data.drive.DeviceInfo
import dev.vmikk.eventtracker.data.drive.DriveApi
import dev.vmikk.eventtracker.data.drive.DriveAuthorizer
import dev.vmikk.eventtracker.data.drive.GoogleDriveConnector
import dev.vmikk.eventtracker.data.drive.OkHttpDriveApi
import dev.vmikk.eventtracker.data.drive.PlayServicesDriveAuthorizer
import dev.vmikk.eventtracker.domain.backup.BackupNotifier
import dev.vmikk.eventtracker.domain.backup.BackupRunner
import dev.vmikk.eventtracker.domain.backup.BackupScheduler
import dev.vmikk.eventtracker.domain.backup.DriveConnector
import dev.vmikk.eventtracker.work.NotificationBackupNotifier
import dev.vmikk.eventtracker.work.WorkManagerBackupScheduler
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
abstract class DriveModule {
    @Binds
    abstract fun bindDriveAuthorizer(impl: PlayServicesDriveAuthorizer): DriveAuthorizer

    @Binds
    abstract fun bindDriveApi(impl: OkHttpDriveApi): DriveApi

    @Binds
    abstract fun bindDriveConnector(impl: GoogleDriveConnector): DriveConnector

    @Binds
    abstract fun bindDeviceInfo(impl: AndroidDeviceInfo): DeviceInfo

    @Binds
    abstract fun bindBackupRunner(impl: DefaultBackupRunner): BackupRunner

    @Binds
    abstract fun bindBackupScheduler(impl: WorkManagerBackupScheduler): BackupScheduler

    @Binds
    abstract fun bindBackupNotifier(impl: NotificationBackupNotifier): BackupNotifier

    companion object {
        @Provides
        @Singleton
        fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
