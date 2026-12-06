package dev.bplog.app.domain.backup

import dev.bplog.app.domain.util.Result
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** The encrypted body is damaged: a chunk failed authentication or the framing is wrong. */
class BackupDamagedException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** The plain header of a backup file (specs/003-data-backup contracts/backup-file.md "Header"). */
class BackupHeader internal constructor(
    val containerVersion: Int,
    val kdf: Int,
    val iterations: Int,
    internal val salt: ByteArray,
    internal val noncePrefix: ByteArray,
    val chunkSize: Int,
    internal val passwordCheck: ByteArray,
) {
    /** The 74 header bytes, big-endian. */
    fun encode(): ByteArray = ByteBuffer.allocate(BackupCrypto.HEADER_SIZE)
        .put(BackupCrypto.MAGIC)
        .putShort(containerVersion.toShort())
        .put(kdf.toByte())
        .putInt(iterations)
        .put(salt)
        .put(noncePrefix)
        .putInt(chunkSize)
        .put(passwordCheck)
        .array()

    /** Bytes 0–41: everything the password check covers. */
    internal fun checkedBytes(): ByteArray = encode().copyOfRange(0, CHECKED_LENGTH)

    internal companion object {
        const val CHECKED_LENGTH = 42
    }
}

/** The AES key of an unlocked backup. Call [clear] when done. */
class BackupKeys internal constructor(internal val aesKey: ByteArray) {
    fun clear() = aesKey.fill(0)
}

/** A new backup's header and keys. */
class BackupSession internal constructor(val header: BackupHeader, val keys: BackupKeys)

/**
 * Password-based encryption of backup files (specs/003-data-backup research B2, B3): PBKDF2-
 * HMAC-SHA256 derives an AES-256 key and a password-check key; the body is AES-256-GCM in
 * fixed-size chunks with nonce `prefix ‖ index ‖ last` and the header as associated data, so
 * changed, reordered, truncated or appended data is always detected (STREAM construction).
 */
object BackupCrypto {
    val MAGIC: ByteArray = "BPLOGBAK".toByteArray(Charsets.US_ASCII)
    const val CONTAINER_VERSION = 1
    const val KDF_PBKDF2_SHA256 = 1
    const val ITERATIONS = 600_000
    const val CHUNK_SIZE = 65_536
    const val HEADER_SIZE = 74

    private const val SALT_SIZE = 16
    private const val NONCE_PREFIX_SIZE = 7
    private const val TAG_BITS = 128
    private const val TAG_SIZE = 16
    private const val MAX_ITERATIONS = 10_000_000
    private const val MIN_CHUNK = 16
    private const val MAX_CHUNK = 1 shl 20

    /** Derives keys from [password] (then cleared) and builds a header with fresh salt and nonce prefix. */
    fun newSession(
        password: CharArray,
        random: SecureRandom = SecureRandom(),
        iterations: Int = ITERATIONS,
        chunkSize: Int = CHUNK_SIZE,
    ): BackupSession {
        require(iterations in 1..MAX_ITERATIONS && chunkSize in MIN_CHUNK..MAX_CHUNK)
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val prefix = ByteArray(NONCE_PREFIX_SIZE).also(random::nextBytes)
        val derived = derive(password, salt, iterations)
        val aesKey = derived.copyOfRange(0, 32)
        val checkKey = derived.copyOfRange(32, 64)
        derived.fill(0)
        val unsigned = BackupHeader(CONTAINER_VERSION, KDF_PBKDF2_SHA256, iterations, salt, prefix, chunkSize, ByteArray(32))
        val check = hmac(checkKey, unsigned.checkedBytes())
        checkKey.fill(0)
        val header = BackupHeader(CONTAINER_VERSION, KDF_PBKDF2_SHA256, iterations, salt, prefix, chunkSize, check)
        return BackupSession(header, BackupKeys(aesKey))
    }

    /** Reads and checks the 74 header bytes; the stream is then positioned at the body. */
    fun readHeader(input: InputStream): Result<BackupHeader, BackupError> {
        val bytes = ByteArray(HEADER_SIZE)
        if (readFully(input, bytes) < HEADER_SIZE) return Result.Error(BackupError.NotABackup)
        val buffer = ByteBuffer.wrap(bytes)
        val magic = ByteArray(MAGIC.size).also { buffer.get(it) }
        if (!magic.contentEquals(MAGIC)) return Result.Error(BackupError.NotABackup)
        val version = buffer.short.toInt() and 0xFFFF
        if (version < 1) return Result.Error(BackupError.NotABackup)
        if (version > CONTAINER_VERSION) return Result.Error(BackupError.NewerVersion)
        val kdf = buffer.get().toInt() and 0xFF
        if (kdf != KDF_PBKDF2_SHA256) return Result.Error(BackupError.NewerVersion)
        val iterations = buffer.int
        val salt = ByteArray(SALT_SIZE).also { buffer.get(it) }
        val prefix = ByteArray(NONCE_PREFIX_SIZE).also { buffer.get(it) }
        val chunkSize = buffer.int
        val check = ByteArray(32).also { buffer.get(it) }
        if (iterations !in 1..MAX_ITERATIONS || chunkSize !in MIN_CHUNK..MAX_CHUNK) {
            return Result.Error(BackupError.NotABackup)
        }
        return Result.Success(BackupHeader(version, kdf, iterations, salt, prefix, chunkSize, check))
    }

    /** Derives the keys for [header] from [password] (then cleared); a wrong password gives WrongPassword. */
    fun unlock(header: BackupHeader, password: CharArray): Result<BackupKeys, BackupError> {
        val derived = derive(password, header.salt, header.iterations)
        val aesKey = derived.copyOfRange(0, 32)
        val checkKey = derived.copyOfRange(32, 64)
        derived.fill(0)
        val expected = hmac(checkKey, header.checkedBytes())
        checkKey.fill(0)
        if (!MessageDigest.isEqual(expected, header.passwordCheck)) {
            aesKey.fill(0)
            return Result.Error(BackupError.WrongPassword)
        }
        return Result.Success(BackupKeys(aesKey))
    }

    /**
     * Writes the header to [out], then encrypts everything written to the returned stream;
     * close() writes the final chunk and closes [out].
     */
    fun encryptingStream(out: OutputStream, session: BackupSession): OutputStream =
        ChunkEncryptingStream(out, session.header, session.keys)

    /** Decrypts the body that follows the header; throws [BackupDamagedException] on any tampering. */
    fun decryptingStream(input: InputStream, header: BackupHeader, keys: BackupKeys): InputStream =
        ChunkDecryptingStream(input, header, keys)

    /** PBKDF2-HMAC-SHA256 over the UTF-8 password, 64 bytes. Clears [password]. */
    internal fun derive(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, 64 * 8)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            password.fill('\u0000')
        }
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(data)
        }

    internal fun nonce(prefix: ByteArray, index: Int, last: Boolean): ByteArray =
        ByteBuffer.allocate(12).put(prefix).putInt(index).put(if (last) 1 else 0).array()

    internal fun readFully(input: InputStream, target: ByteArray): Int {
        var read = 0
        while (read < target.size) {
            val n = input.read(target, read, target.size - read)
            if (n < 0) break
            read += n
        }
        return read
    }

    private class ChunkEncryptingStream(
        out: OutputStream,
        private val header: BackupHeader,
        keys: BackupKeys,
    ) : OutputStream() {
        private val out = DataOutputStream(out)
        private val aad = header.encode()
        private val key = SecretKeySpec(keys.aesKey, "AES")
        private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        private val buffer = ByteArray(header.chunkSize)
        private var length = 0
        private var index = 0
        private var closed = false

        init {
            this.out.write(aad)
        }

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            check(!closed) { "stream closed" }
            var offset = off
            var remaining = len
            while (remaining > 0) {
                // A full buffer is written only once more data arrives, so the final chunk is
                // always the one written by close().
                if (length == buffer.size) emit(last = false)
                val n = minOf(remaining, buffer.size - length)
                System.arraycopy(b, offset, buffer, length, n)
                length += n
                offset += n
                remaining -= n
            }
        }

        private fun emit(last: Boolean) {
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce(header.noncePrefix, index, last)))
            cipher.updateAAD(aad)
            val sealed = cipher.doFinal(buffer, 0, length)
            out.writeInt(sealed.size)
            out.write(sealed)
            index++
            length = 0
        }

        override fun flush() = out.flush()

        override fun close() {
            if (closed) return
            closed = true
            try {
                emit(last = true)
                out.flush()
            } finally {
                buffer.fill(0)
                out.close()
            }
        }
    }

    private class ChunkDecryptingStream(
        input: InputStream,
        private val header: BackupHeader,
        keys: BackupKeys,
    ) : InputStream() {
        private val input = PushbackInputStream(input, 1)
        private val aad = header.encode()
        private val key = SecretKeySpec(keys.aesKey, "AES")
        private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        private var current = ByteArray(0)
        private var position = 0
        private var index = 0
        private var finished = false

        override fun read(): Int {
            if (!fill()) return -1
            return current[position++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!fill()) return -1
            val n = minOf(len, current.size - position)
            System.arraycopy(current, position, b, off, n)
            position += n
            return n
        }

        private fun fill(): Boolean {
            while (position >= current.size) {
                if (finished) return false
                readChunk()
            }
            return true
        }

        private fun readChunk() {
            val lengthBytes = ByteArray(4)
            if (readFully(input, lengthBytes) < 4) throw BackupDamagedException("missing chunk $index")
            val length = ByteBuffer.wrap(lengthBytes).int
            if (length < TAG_SIZE || length > header.chunkSize + TAG_SIZE) {
                throw BackupDamagedException("bad chunk length $length")
            }
            val sealed = ByteArray(length)
            if (readFully(input, sealed) < length) throw BackupDamagedException("truncated chunk $index")
            val next = input.read()
            val last = next == -1
            if (!last) input.unread(next)
            val plain = try {
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce(header.noncePrefix, index, last)))
                cipher.updateAAD(aad)
                cipher.doFinal(sealed)
            } catch (e: GeneralSecurityException) {
                throw BackupDamagedException("chunk $index failed authentication", e)
            }
            if (!last && plain.size != header.chunkSize) throw BackupDamagedException("short chunk $index")
            current = plain
            position = 0
            index++
            if (last) finished = true
        }

        override fun close() = input.close()
    }
}
