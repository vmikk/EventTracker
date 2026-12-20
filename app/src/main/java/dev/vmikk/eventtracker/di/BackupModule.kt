package dev.vmikk.eventtracker.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.vmikk.eventtracker.data.backup.AndroidDocumentStore
import dev.vmikk.eventtracker.data.backup.AndroidKeystoreWrapper
import dev.vmikk.eventtracker.data.backup.DefaultBackupService
import dev.vmikk.eventtracker.data.backup.KeyWrapper
import dev.vmikk.eventtracker.data.backup.KeystorePassphraseStore
import dev.vmikk.eventtracker.data.backup.LocalFolderDestinationFactory
import dev.vmikk.eventtracker.data.backup.RoomBackupRepository
import dev.vmikk.eventtracker.domain.backup.BackupRepository
import dev.vmikk.eventtracker.domain.backup.BackupService
import dev.vmikk.eventtracker.domain.backup.DocumentStore
import dev.vmikk.eventtracker.domain.backup.FolderDestinationFactory
import dev.vmikk.eventtracker.domain.backup.PassphraseStore

@Module
@InstallIn(SingletonComponent::class)
abstract class BackupModule {
    @Binds
    abstract fun bindBackupRepository(impl: RoomBackupRepository): BackupRepository

    @Binds
    abstract fun bindBackupService(impl: DefaultBackupService): BackupService

    @Binds
    abstract fun bindPassphraseStore(impl: KeystorePassphraseStore): PassphraseStore

    @Binds
    abstract fun bindKeyWrapper(impl: AndroidKeystoreWrapper): KeyWrapper

    @Binds
    abstract fun bindDocumentStore(impl: AndroidDocumentStore): DocumentStore

    @Binds
    abstract fun bindFolderDestinationFactory(impl: LocalFolderDestinationFactory): FolderDestinationFactory
}
