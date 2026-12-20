package dev.vmikk.eventtracker.data.backup

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Software AES-GCM stand-in for the Android Keystore (not available under Robolectric). */
private class FakeKeyWrapper(var key: SecretKey = newKey()) : KeyWrapper {
    var wrapped = 0

    override fun wrap(plain: ByteArray): ByteArray {
        wrapped++
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        return iv + cipher.doFinal(plain)
    }

    override fun unwrap(blob: ByteArray): ByteArray {
        if (blob.size <= 12) throw GeneralSecurityException("short")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, blob, 0, 12))
        return cipher.doFinal(blob, 12, blob.size - 12)
    }

    companion object {
        fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }
}

@RunWith(RobolectricTestRunner::class)
class KeystorePassphraseStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val wrapper = FakeKeyWrapper()

    private fun TestScope.store() = KeystorePassphraseStore(
        PreferenceDataStoreFactory.create(
            scope = backgroundScope + UnconfinedTestDispatcher(testScheduler),
            produceFile = { tmp.newFile("secret.preferences_pb").also { it.delete() } },
        ),
        wrapper,
        UnconfinedTestDispatcher(testScheduler),
    )

    @Test
    fun `empty store has no passphrase`() = runTest {
        val store = store()
        assertFalse(store.hasPassphrase.first())
        assertNull(store.get())
    }

    @Test
    fun `set then get round-trips non-ascii passphrase`() = runTest {
        val store = store()
        val secret = "pässfräse 🔑 õun".toCharArray()
        store.set(secret.copyOf())
        assertTrue(store.hasPassphrase.first())
        assertArrayEquals(secret, store.get())
        assertTrue(wrapper.wrapped == 1)
    }

    @Test
    fun `clear removes it`() = runTest {
        val store = store()
        store.set("correct horse".toCharArray())
        store.clear()
        assertFalse(store.hasPassphrase.first())
        assertNull(store.get())
    }

    @Test
    fun `undecryptable value is discarded instead of crashing`() = runTest {
        val store = store()
        store.set("correct horse".toCharArray())
        wrapper.key = FakeKeyWrapper.newKey() // e.g. app data restored on another device
        assertNull(store.get())
        assertFalse(store.hasPassphrase.first())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `empty passphrase is rejected`() = runTest {
        store().set(CharArray(0))
    }

    @Test
    fun `utf8 helpers round-trip`() {
        val chars = "a€😀".toCharArray()
        assertArrayEquals(chars, utf8Decode(utf8Encode(chars)))
    }
}
