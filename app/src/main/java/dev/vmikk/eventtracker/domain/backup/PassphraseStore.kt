package dev.vmikk.eventtracker.domain.backup

import kotlinx.coroutines.flow.Flow

/**
 * The backup passphrase kept on this device so backups can be made without asking (encrypted at rest with an
 * Android Keystore key). The passphrase itself is NOT device-bound: a backup can always be decrypted on any device
 * by typing it. Losing it means encrypted backups cannot be restored.
 */
interface PassphraseStore {
    /** True when a passphrase is stored, i.e. backups are encrypted. */
    val hasPassphrase: Flow<Boolean>

    /** The stored passphrase (caller wipes it after use), or null if none / no longer decryptable on this device. */
    suspend fun get(): CharArray?

    suspend fun set(passphrase: CharArray)

    suspend fun clear()
}

/** Minimum length of a backup passphrase. */
const val MIN_PASSPHRASE_LENGTH = 8
