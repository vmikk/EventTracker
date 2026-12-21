package dev.vmikk.eventtracker.data.backup

import dev.vmikk.eventtracker.data.backup.BackupContainer.Kind
import dev.vmikk.eventtracker.domain.backup.BackupException
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupContainerTest {
    private val json = """{"format":"x","name":"héllo ✓"}""".toByteArray(Charsets.UTF_8)
    private val pass = "correct horse".toCharArray()
    private val fast = BackupContainer.MIN_ITERATIONS

    private fun problemOf(block: () -> Unit): BackupProblem {
        try {
            block()
        } catch (e: BackupException) {
            return e.problem
        }
        fail("expected BackupException")
        error("unreachable")
    }

    private fun gzip(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(data) }
        return out.toByteArray()
    }

    private fun encrypted(): ByteArray = BackupContainer.encode(json, pass, fast)

    @Test
    fun roundTripUnencrypted() {
        val bytes = BackupContainer.encode(json, null)
        assertEquals(Kind.CONTAINER, BackupContainer.detect(bytes))
        assertFalse(BackupContainer.isEncrypted(bytes))
        assertArrayEquals(json, BackupContainer.decode(bytes, null))
    }

    @Test
    fun roundTripEncryptedNonAsciiPassphrase() {
        val p = "pässwörd-пароль-🔑".toCharArray()
        val bytes = BackupContainer.encode(json, p, fast)
        assertTrue(BackupContainer.isEncrypted(bytes))
        assertArrayEquals(json, BackupContainer.decode(bytes, p))
    }

    @Test
    fun roundTripWithDefaultIterations() {
        val bytes = BackupContainer.encode(json, pass)
        assertEquals(BackupContainer.DEFAULT_ITERATIONS, ByteBuffer.wrap(bytes).getInt(7))
        assertArrayEquals(json, BackupContainer.decode(bytes, pass))
    }

    @Test
    fun encryptedHeaderLayout() {
        val bytes = encrypted()
        assertArrayEquals(BackupContainer.MAGIC, bytes.copyOfRange(0, 4))
        assertEquals(1, bytes[4].toInt())
        assertEquals(1, bytes[5].toInt())
        assertEquals(1, bytes[6].toInt())
        assertEquals(fast, ByteBuffer.wrap(bytes).getInt(7))
        assertEquals(16, bytes[11].toInt())
        assertEquals(12, bytes[12 + 16].toInt())
        assertTrue(bytes.size > 13 + 16 + 12 + 16)
    }

    @Test
    fun unencryptedHeaderLayout() {
        val bytes = BackupContainer.encode(json, null)
        assertArrayEquals(BackupContainer.MAGIC, bytes.copyOfRange(0, 4))
        assertEquals(1, bytes[4].toInt())
        assertEquals(0, bytes[5].toInt())
        assertEquals(0x1f, bytes[6].toInt())
        assertEquals(0x8b.toByte(), bytes[7])
    }

    @Test
    fun freshSaltAndIvPerEncode() {
        val a = encrypted()
        val b = encrypted()
        assertNotEquals(a.copyOfRange(12, 12 + 16).toList(), b.copyOfRange(12, 12 + 16).toList())
        assertNotEquals(a.copyOfRange(29, 41).toList(), b.copyOfRange(29, 41).toList())
        assertNotEquals(a.toList(), b.toList())
    }

    @Test
    fun passphraseUnchangedByEncodeAndDecode() {
        val p = "secret ü".toCharArray()
        val copy = p.copyOf()
        val bytes = BackupContainer.encode(json, p, fast)
        assertArrayEquals(copy, p)
        BackupContainer.decode(bytes, p)
        assertArrayEquals(copy, p)
    }

    @Test
    fun wrongPassphrase() {
        val bytes = encrypted()
        assertEquals(
            BackupProblem.WRONG_PASSPHRASE,
            problemOf { BackupContainer.decode(bytes, "nope".toCharArray()) },
        )
    }

    @Test
    fun tamperedCiphertext() {
        val bytes = encrypted()
        bytes[bytes.size - 20] = (bytes[bytes.size - 20].toInt() xor 1).toByte()
        assertEquals(BackupProblem.WRONG_PASSPHRASE, problemOf { BackupContainer.decode(bytes, pass) })
    }

    @Test
    fun tamperedIterationsAreAuthenticated() {
        val bytes = encrypted()
        ByteBuffer.wrap(bytes).putInt(7, fast + 1)
        assertEquals(BackupProblem.WRONG_PASSPHRASE, problemOf { BackupContainer.decode(bytes, pass) })
    }

    @Test
    fun tamperedSaltIsAuthenticated() {
        val bytes = encrypted()
        bytes[12] = (bytes[12].toInt() xor 1).toByte()
        assertEquals(BackupProblem.WRONG_PASSPHRASE, problemOf { BackupContainer.decode(bytes, pass) })
    }

    @Test
    fun encryptedWithoutPassphrase() {
        val bytes = encrypted()
        assertEquals(BackupProblem.PASSPHRASE_REQUIRED, problemOf { BackupContainer.decode(bytes, null) })
        assertEquals(BackupProblem.PASSPHRASE_REQUIRED, problemOf { BackupContainer.decode(bytes, CharArray(0)) })
    }

    @Test
    fun passphraseIgnoredForUnencrypted() {
        val bytes = BackupContainer.encode(json, null)
        assertArrayEquals(json, BackupContainer.decode(bytes, "whatever".toCharArray()))
    }

    @Test
    fun truncationNeverEscapesAsOtherException() {
        val enc = encrypted()
        val plain = BackupContainer.encode(json, null)
        val allowed = setOf(BackupProblem.CORRUPT, BackupProblem.WRONG_PASSPHRASE, BackupProblem.NOT_A_BACKUP)
        for (bytes in listOf(enc, plain)) {
            for (len in listOf(0, 1, 3, 4, 5, 6, 7, 10, 11, 12, 20, 28, 29, 35, 41, 42, 50, bytes.size - 1)) {
                if (len >= bytes.size) continue
                val problem = problemOf { BackupContainer.decode(bytes.copyOf(len), pass) }
                assertTrue("len=$len problem=$problem", problem in allowed)
            }
        }
    }

    @Test
    fun truncatedHeaderIsCorrupt() {
        val enc = encrypted()
        assertEquals(BackupProblem.CORRUPT, problemOf { BackupContainer.decode(enc.copyOf(5), pass) })
        assertEquals(BackupProblem.CORRUPT, problemOf { BackupContainer.decode(enc.copyOf(20), pass) })
    }

    @Test
    fun truncatedCiphertextFailsAuthentication() {
        val enc = encrypted()
        assertEquals(
            BackupProblem.WRONG_PASSPHRASE,
            problemOf { BackupContainer.decode(enc.copyOf(enc.size - 3), pass) },
        )
    }

    @Test
    fun newerVersion() {
        val bytes = encrypted()
        bytes[4] = 2
        assertEquals(BackupProblem.NEWER_FORMAT, problemOf { BackupContainer.decode(bytes, pass) })
    }

    @Test
    fun unknownFlagBit() {
        val bytes = encrypted()
        bytes[5] = 0x03
        assertEquals(BackupProblem.NEWER_FORMAT, problemOf { BackupContainer.decode(bytes, pass) })
    }

    @Test
    fun unknownKdf() {
        val bytes = encrypted()
        bytes[6] = 2
        assertEquals(BackupProblem.NEWER_FORMAT, problemOf { BackupContainer.decode(bytes, pass) })
    }

    @Test
    fun iterationsOutOfRangeInHeader() {
        for (bad in listOf(0, fast - 1, BackupContainer.MAX_ITERATIONS + 1, -1)) {
            val bytes = encrypted()
            ByteBuffer.wrap(bytes).putInt(7, bad)
            assertEquals("iterations=$bad", BackupProblem.CORRUPT, problemOf { BackupContainer.decode(bytes, pass) })
        }
    }

    @Test
    fun badSaltOrIvLengthIsCorrupt() {
        val a = encrypted()
        a[11] = 8
        assertEquals(BackupProblem.CORRUPT, problemOf { BackupContainer.decode(a, pass) })
        val b = encrypted()
        b[28] = 8
        assertEquals(BackupProblem.CORRUPT, problemOf { BackupContainer.decode(b, pass) })
    }

    @Test
    fun corruptGzipInsideUnencryptedContainer() {
        val bytes = BackupContainer.encode(json, null)
        val broken = bytes.copyOf(bytes.size - 10)
        assertEquals(BackupProblem.CORRUPT, problemOf { BackupContainer.decode(broken, null) })
    }

    @Test
    fun encodeRejectsBadArguments() {
        try {
            BackupContainer.encode(json, CharArray(0), fast)
            fail()
        } catch (_: IllegalArgumentException) {
        }
        for (bad in listOf(fast - 1, BackupContainer.MAX_ITERATIONS + 1)) {
            try {
                BackupContainer.encode(json, pass, bad)
                fail()
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test
    fun encodeUsesGivenRandom() {
        // Not a seeded "SHA1PRNG": which provider serves it depends on what earlier tests in the JVM registered,
        // and some ignore the seed (flaky). A counting stub is deterministic everywhere.
        val a = BackupContainer.encode(json, pass, fast, CountingRandom())
        val b = BackupContainer.encode(json, pass, fast, CountingRandom())
        assertArrayEquals(a, b)
    }

    /** Deterministic [SecureRandom] for tests: fills bytes with 0, 1, 2, … */
    private class CountingRandom : SecureRandom() {
        private var next = 0

        override fun nextBytes(bytes: ByteArray) {
            for (i in bytes.indices) bytes[i] = (next++).toByte()
        }
    }

    @Test
    fun detectKinds() {
        assertEquals(Kind.CONTAINER, BackupContainer.detect(BackupContainer.encode(json, null)))
        assertEquals(Kind.GZIP_JSON, BackupContainer.detect(gzip(json)))
        assertEquals(Kind.PLAIN_JSON, BackupContainer.detect(json))
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        assertEquals(Kind.PLAIN_JSON, BackupContainer.detect(bom + " \r\n\t".toByteArray() + json))
        assertEquals(Kind.UNKNOWN, BackupContainer.detect("hello".toByteArray()))
        assertEquals(Kind.UNKNOWN, BackupContainer.detect("[1,2]".toByteArray()))
        assertEquals(Kind.UNKNOWN, BackupContainer.detect(ByteArray(0)))
        assertEquals(Kind.UNKNOWN, BackupContainer.detect(bom))
        assertEquals(Kind.UNKNOWN, BackupContainer.detect(byteArrayOf(0x1f)))
    }

    @Test
    fun isEncryptedOnlyForEncryptedContainers() {
        assertTrue(BackupContainer.isEncrypted(encrypted()))
        assertFalse(BackupContainer.isEncrypted(BackupContainer.encode(json, null)))
        assertFalse(BackupContainer.isEncrypted(gzip(json)))
        assertFalse(BackupContainer.isEncrypted(json))
        assertFalse(BackupContainer.isEncrypted(ByteArray(0)))
        assertFalse(BackupContainer.isEncrypted(BackupContainer.MAGIC + 1.toByte()))
    }

    @Test
    fun decodeBareGzip() {
        assertArrayEquals(json, BackupContainer.decode(gzip(json), null))
    }

    @Test
    fun decodeBadBareGzipIsCorrupt() {
        val g = gzip(json)
        assertEquals(BackupProblem.CORRUPT, problemOf { BackupContainer.decode(g.copyOf(g.size - 12), null) })
        val flipped = g.copyOf().also { it[it.size - 6] = (it[it.size - 6].toInt() xor 0x55).toByte() }
        assertEquals(BackupProblem.CORRUPT, problemOf { BackupContainer.decode(flipped, null) })
    }

    @Test
    fun decodePlainJsonStripsBom() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        assertArrayEquals(json, BackupContainer.decode(json, null))
        assertArrayEquals(" \n".toByteArray() + json, BackupContainer.decode(bom + " \n".toByteArray() + json, null))
    }

    @Test
    fun decodeUnknownIsNotABackup() {
        assertEquals(BackupProblem.NOT_A_BACKUP, problemOf { BackupContainer.decode("nope".toByteArray(), null) })
        assertEquals(BackupProblem.NOT_A_BACKUP, problemOf { BackupContainer.decode(ByteArray(0), null) })
    }

    @Test
    fun decompressionBombGuard() {
        val big = ByteArray(10_000) { 'a'.code.toByte() }
        val bytes = BackupContainer.encode(big, null)
        assertEquals(big.size, BackupContainer.decode(bytes, null, 10_000).size)
        assertEquals(BackupProblem.CORRUPT, problemOf { BackupContainer.decode(bytes, null, 9_999) })
        assertEquals(BackupProblem.CORRUPT, problemOf { BackupContainer.decode(gzip(big), null, 100) })
        val enc = BackupContainer.encode(big, pass, fast)
        assertEquals(BackupProblem.CORRUPT, problemOf { BackupContainer.decode(enc, pass, 100) })
    }
}
