package dev.vmikk.eventtracker.data.backup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.vmikk.eventtracker.di.IoDispatcher
import dev.vmikk.eventtracker.domain.backup.PassphraseStore
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Encrypts small secrets with a key that never leaves this device. Output = iv (12 bytes) ‖ ciphertext+tag.
 * Implementations throw [GeneralSecurityException] when the blob cannot be decrypted (key gone, data damaged).
 */
interface KeyWrapper {
    fun wrap(plain: ByteArray): ByteArray

    fun unwrap(blob: ByteArray): ByteArray
}

/** AES-256-GCM key in the Android Keystore; no user authentication (needed by the background backup worker). */
class AndroidKeystoreWrapper @Inject constructor() : KeyWrapper {
    override fun wrap(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun unwrap(blob: ByteArray): ByteArray {
        if (blob.size <= IV_BYTES) throw GeneralSecurityException("blob too short")
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        val key = keyStore.getKey(ALIAS, null) as? SecretKey ?: throw GeneralSecurityException("key missing")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, blob, 0, IV_BYTES))
        return cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "backup_passphrase_wrap"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val KEY_BITS = 256
    }
}

/**
 * [PassphraseStore] keeping the passphrase wrapped by [KeyWrapper] in the settings DataStore (which is excluded from
 * Android cloud backup / device transfer). If the wrapped value can no longer be decrypted (e.g. data copied to
 * another device), it is discarded and [get] returns null: the user re-enters the passphrase; backups stay
 * readable because they are encrypted with a key derived from the passphrase, not from the Keystore.
 */
class KeystorePassphraseStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val wrapper: KeyWrapper,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : PassphraseStore {

    override val hasPassphrase: Flow<Boolean> = dataStore.data.map { it[KEY] != null }.distinctUntilChanged()

    override suspend fun get(): CharArray? = withContext(io) {
        val stored = dataStore.data.first()[KEY] ?: return@withContext null
        val plain = try {
            wrapper.unwrap(Base64.decode(stored, Base64.NO_WRAP))
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        if (plain == null) {
            clear()
            return@withContext null
        }
        try {
            utf8Decode(plain)
        } finally {
            plain.fill(0)
        }
    }

    override suspend fun set(passphrase: CharArray) {
        require(passphrase.isNotEmpty()) { "empty passphrase" }
        withContext(io) {
            val plain = utf8Encode(passphrase)
            val blob = try {
                wrapper.wrap(plain)
            } finally {
                plain.fill(0)
            }
            dataStore.edit { it[KEY] = Base64.encodeToString(blob, Base64.NO_WRAP) }
        }
    }

    override suspend fun clear() {
        dataStore.edit { it.remove(KEY) }
    }

    private companion object {
        val KEY = stringPreferencesKey("backup_passphrase_wrapped")
    }
}

/** UTF-8 encoding without creating an immutable String of the secret. */
internal fun utf8Encode(chars: CharArray): ByteArray {
    val buffer: ByteBuffer = Charsets.UTF_8.newEncoder().encode(CharBuffer.wrap(chars))
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    if (buffer.hasArray()) buffer.array().fill(0)
    return bytes
}

/** Decodes UTF-8 [bytes] into chars, clearing the intermediate char buffer afterwards. */
internal fun utf8Decode(bytes: ByteArray): CharArray {
    val buffer: CharBuffer = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes))
    val chars = CharArray(buffer.remaining())
    buffer.get(chars)
    if (buffer.hasArray()) buffer.array().fill('\u0000')
    return chars
}
