package dev.vmikk.eventtracker.data.backup

import dev.vmikk.eventtracker.domain.backup.BackupException
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Binary backup container (`.etbk`). Payload = gzip(UTF-8 JSON of a BackupDocument).
 *
 * Layout (all integers big-endian):
 * ```
 * offset size
 * 0      4    magic "ETBK" (0x45 0x54 0x42 0x4B)
 * 4      1    container version = 1
 * 5      1    flags: bit0 = encrypted; other bits must be 0 (else NEWER_FORMAT)
 * --- if encrypted:
 * 6      1    kdf id: 1 = PBKDF2-HMAC-SHA256
 * 7      4    iterations (int32, ≥ MIN_ITERATIONS, ≤ MAX_ITERATIONS)
 * 11     1    salt length S (16)
 * 12     S    salt
 * 12+S   1    iv length N (12)
 * 13+S   N    iv
 * 13+S+N …    AES-256-GCM ciphertext of the payload, 128-bit tag appended; AAD = all header bytes before it
 * --- if not encrypted:
 * 6      …    payload
 * ```
 * The header is authenticated as AAD, so changing iterations/salt/flags is detected as WRONG_PASSPHRASE.
 * Key = PBKDF2WithHmacSHA256(passphrase, salt, iterations, 256 bits). Fresh random salt and iv per file.
 */
object BackupContainer {
    val MAGIC = byteArrayOf(0x45, 0x54, 0x42, 0x4B)
    const val VERSION: Byte = 1
    const val DEFAULT_ITERATIONS = 310_000
    const val MIN_ITERATIONS = 100_000
    const val MAX_ITERATIONS = 10_000_000

    enum class Kind {
        /** `.etbk` container. */
        CONTAINER,

        /** Bare gzip stream (assumed gzip'd JSON). */
        GZIP_JSON,

        /** Plain JSON text (first non-whitespace char after an optional UTF-8 BOM is `{`). */
        PLAIN_JSON,
        UNKNOWN,
    }

    private const val FLAG_ENCRYPTED = 1
    private const val KDF_PBKDF2_SHA256 = 1
    private const val SALT_LENGTH = 16
    private const val IV_LENGTH = 12
    private const val TAG_BITS = 128
    private const val TAG_BYTES = TAG_BITS / 8
    private const val KEY_BITS = 256
    private const val HEADER_FIXED = 6
    private const val MAX_PAYLOAD_BYTES = 256 * 1024 * 1024
    private val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    fun detect(bytes: ByteArray): Kind = when {
        bytes.startsWith(MAGIC) -> Kind.CONTAINER
        bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte() -> Kind.GZIP_JSON
        bytes.getOrNull(jsonStart(bytes)) == '{'.code.toByte() -> Kind.PLAIN_JSON
        else -> Kind.UNKNOWN
    }

    /** True only for a CONTAINER with the encrypted flag. */
    fun isEncrypted(bytes: ByteArray): Boolean =
        detect(bytes) == Kind.CONTAINER && bytes.size > 5 && (bytes[5].toInt() and FLAG_ENCRYPTED) != 0

    /**
     * Wraps [json] (UTF-8 bytes) into a container. Encrypted iff [passphrase] != null (must be non-empty).
     * Does not modify or keep [passphrase].
     */
    fun encode(
        json: ByteArray,
        passphrase: CharArray?,
        iterations: Int = DEFAULT_ITERATIONS,
        random: SecureRandom = SecureRandom(),
    ): ByteArray {
        require(passphrase == null || passphrase.isNotEmpty()) { "passphrase must not be empty" }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "iterations out of range: $iterations" }
        val payload = gzip(json)
        if (passphrase == null) {
            return ByteArrayOutputStream(HEADER_FIXED + payload.size).apply {
                write(MAGIC)
                write(VERSION.toInt())
                write(0)
                write(payload)
            }.toByteArray()
        }
        val salt = ByteArray(SALT_LENGTH).also(random::nextBytes)
        val iv = ByteArray(IV_LENGTH).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_FIXED + 1 + 4 + 1 + SALT_LENGTH + 1 + IV_LENGTH).apply {
            put(MAGIC)
            put(VERSION)
            put(FLAG_ENCRYPTED.toByte())
            put(KDF_PBKDF2_SHA256.toByte())
            putInt(iterations)
            put(SALT_LENGTH.toByte())
            put(salt)
            put(IV_LENGTH.toByte())
            put(iv)
        }.array()
        val ciphertext = crypt(Cipher.ENCRYPT_MODE, passphrase, salt, iterations, iv, header, payload)
        return header + ciphertext
    }

    /**
     * Returns the UTF-8 JSON bytes from any [Kind] except UNKNOWN. Passphrase is ignored for unencrypted input.
     * @throws BackupException NOT_A_BACKUP (UNKNOWN kind), NEWER_FORMAT (container version > 1, unknown flag bits or
     *   kdf id), CORRUPT (truncated header, bad gzip, out-of-range lengths/iterations), PASSPHRASE_REQUIRED,
     *   WRONG_PASSPHRASE (GCM auth failure).
     */
    fun decode(bytes: ByteArray, passphrase: CharArray?): ByteArray = decode(bytes, passphrase, MAX_PAYLOAD_BYTES)

    /** [decode] with a configurable limit on the decompressed payload size (decompression-bomb guard). */
    internal fun decode(bytes: ByteArray, passphrase: CharArray?, maxPayloadBytes: Int): ByteArray = try {
        when (detect(bytes)) {
            Kind.UNKNOWN -> throw BackupException(BackupProblem.NOT_A_BACKUP)
            Kind.PLAIN_JSON -> bytes.copyOfRange(if (bytes.startsWith(UTF8_BOM)) UTF8_BOM.size else 0, bytes.size)
            Kind.GZIP_JSON -> gunzip(bytes, maxPayloadBytes)
            Kind.CONTAINER -> gunzip(containerPayload(bytes, passphrase), maxPayloadBytes)
        }
    } catch (e: BackupException) {
        throw e
    } catch (e: RuntimeException) {
        throw BackupException(BackupProblem.CORRUPT, cause = e)
    }

    private fun containerPayload(bytes: ByteArray, passphrase: CharArray?): ByteArray {
        if (bytes.size < HEADER_FIXED) throw BackupException(BackupProblem.CORRUPT, "truncated header")
        val version = bytes[4].toInt() and 0xff
        if (version > VERSION) throw BackupException(BackupProblem.NEWER_FORMAT, "container version $version")
        if (version < VERSION) throw BackupException(BackupProblem.CORRUPT, "container version $version")
        val flags = bytes[5].toInt() and 0xff
        if (flags and FLAG_ENCRYPTED.inv() != 0) throw BackupException(BackupProblem.NEWER_FORMAT, "unknown flags")
        if (flags and FLAG_ENCRYPTED == 0) return bytes.copyOfRange(HEADER_FIXED, bytes.size)

        val buf = ByteBuffer.wrap(bytes).apply { position(HEADER_FIXED) }
        fun truncated(): Nothing = throw BackupException(BackupProblem.CORRUPT, "truncated header")
        if (buf.remaining() < 1 + 4 + 1) truncated()
        if (buf.get().toInt() != KDF_PBKDF2_SHA256) throw BackupException(BackupProblem.NEWER_FORMAT, "unknown kdf")
        val iterations = buf.getInt()
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
            throw BackupException(BackupProblem.CORRUPT, "iterations out of range")
        }
        if ((buf.get().toInt() and 0xff) != SALT_LENGTH || buf.remaining() < SALT_LENGTH + 1) {
            if (buf.remaining() < SALT_LENGTH + 1) truncated()
            throw BackupException(BackupProblem.CORRUPT, "bad salt length")
        }
        val salt = ByteArray(SALT_LENGTH).also(buf::get)
        if ((buf.get().toInt() and 0xff) != IV_LENGTH) throw BackupException(BackupProblem.CORRUPT, "bad iv length")
        if (buf.remaining() < IV_LENGTH + TAG_BYTES) truncated()
        val iv = ByteArray(IV_LENGTH).also(buf::get)
        val headerSize = buf.position()
        if (passphrase == null || passphrase.isEmpty()) throw BackupException(BackupProblem.PASSPHRASE_REQUIRED)
        val header = bytes.copyOfRange(0, headerSize)
        val ciphertext = bytes.copyOfRange(headerSize, bytes.size)
        return try {
            crypt(Cipher.DECRYPT_MODE, passphrase, salt, iterations, iv, header, ciphertext)
        } catch (e: GeneralSecurityException) {
            throw BackupException(BackupProblem.WRONG_PASSPHRASE, cause = e)
        }
    }

    private fun crypt(
        mode: Int,
        passphrase: CharArray,
        salt: ByteArray,
        iterations: Int,
        iv: ByteArray,
        aad: ByteArray,
        data: ByteArray,
    ): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        val keyBytes = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(mode, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(aad)
            return cipher.doFinal(data)
        } finally {
            keyBytes.fill(0)
        }
    }

    private fun gzip(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size / 4 + 32)
        GZIPOutputStream(out).use { it.write(data) }
        return out.toByteArray()
    }

    private fun gunzip(data: ByteArray, maxBytes: Int): ByteArray {
        try {
            GZIPInputStream(ByteArrayInputStream(data)).use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) throw BackupException(BackupProblem.CORRUPT, "payload too large")
                    out.write(buffer, 0, n)
                }
                return out.toByteArray()
            }
        } catch (e: IOException) {
            throw BackupException(BackupProblem.CORRUPT, "bad gzip", e)
        }
    }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
        size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

    /** Index of the first byte after an optional UTF-8 BOM and ASCII whitespace. */
    private fun jsonStart(bytes: ByteArray): Int {
        var i = if (bytes.startsWith(UTF8_BOM)) UTF8_BOM.size else 0
        while (i < bytes.size && bytes[i].toInt().toChar() in " \t\r\n") i++
        return i
    }
}
