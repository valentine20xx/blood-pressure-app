package dev.bplog.app.domain.backup

import dev.bplog.app.domain.util.Result
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * specs/003-data-backup contracts/backup-file.md (header, chunked AES-256-GCM) and
 * contracts/domain-api.md "BackupCrypto" cases. A low iteration count and small chunks keep the
 * tests fast; the production values are asserted separately.
 */
class BackupCryptoTest {

    private val random = SecureRandom()
    private val password = "correct horse".toCharArray()
    private val fastIterations = 1_000
    private val smallChunk = 16

    /** Encrypts [plain] and returns the whole file (header + body). */
    private fun encrypt(plain: ByteArray, pw: CharArray = password.copyOf(), chunk: Int = smallChunk): ByteArray {
        val out = ByteArrayOutputStream()
        val session = BackupCrypto.newSession(pw, random, iterations = fastIterations, chunkSize = chunk)
        BackupCrypto.encryptingStream(out, session).use { it.write(plain) }
        return out.toByteArray()
    }

    /** Reads the file back; returns the plaintext or the error. */
    private fun decrypt(file: ByteArray, pw: CharArray = password.copyOf()): Result<ByteArray, BackupError> {
        val input = ByteArrayInputStream(file)
        val header = when (val h = BackupCrypto.readHeader(input)) {
            is Result.Error -> return h
            is Result.Success -> h.data
        }
        val keys = when (val k = BackupCrypto.unlock(header, pw)) {
            is Result.Error -> return k
            is Result.Success -> k.data
        }
        return try {
            Result.Success(BackupCrypto.decryptingStream(input, header, keys).use { it.readBytes() })
        } catch (e: BackupDamagedException) {
            Result.Error(BackupError.Damaged)
        }
    }

    private fun errorOf(file: ByteArray, pw: CharArray = password.copyOf()) =
        assertIs<Result.Error<BackupError>>(decrypt(file, pw)).error

    private fun bytes(n: Int) = ByteArray(n) { (it * 7 + 3).toByte() }

    @Test
    fun productionParameters() {
        assertEquals(600_000, BackupCrypto.ITERATIONS)
        assertEquals(65_536, BackupCrypto.CHUNK_SIZE)
        assertEquals(74, BackupCrypto.HEADER_SIZE)
        val header = BackupCrypto.newSession(password.copyOf(), random, iterations = fastIterations).header.encode()
        assertEquals(74, header.size)
        assertContentEquals("BPLOGBAK".toByteArray(), header.copyOfRange(0, 8))
        assertEquals(1, header[9].toInt(), "container version 1, big-endian")
        assertEquals(1, header[10].toInt(), "kdf 1 = PBKDF2-HMAC-SHA256")
    }

    @Test
    fun roundTripsBodiesOfEverySize() {
        for (size in listOf(0, 1, smallChunk, smallChunk + 1, 5 * smallChunk)) {
            val plain = bytes(size)
            val result = decrypt(encrypt(plain))
            assertContentEquals(plain, assertIs<Result.Success<ByteArray>>(result).data, "size $size")
        }
    }

    @Test
    fun roundTripsWithTheProductionChunkSize() {
        val plain = bytes(200_000)
        assertContentEquals(plain, assertIs<Result.Success<ByteArray>>(decrypt(encrypt(plain, chunk = 65_536))).data)
    }

    @Test
    fun aChangedByteInAChunkIsDamaged() {
        val file = encrypt(bytes(3 * smallChunk))
        for (i in BackupCrypto.HEADER_SIZE until file.size) {
            val changed = file.copyOf().also { it[i] = (it[i].toInt() xor 0x01).toByte() }
            assertEquals(BackupError.Damaged, errorOf(changed), "byte $i")
        }
    }

    @Test
    fun aChangedHeaderByteIsAWrongPasswordOrNotABackup() {
        val file = encrypt(bytes(20))
        for (i in 0 until BackupCrypto.HEADER_SIZE) {
            val changed = file.copyOf().also { it[i] = (it[i].toInt() xor 0x01).toByte() }
            val error = errorOf(changed)
            assertTrue(
                error == BackupError.WrongPassword || error == BackupError.NotABackup || error == BackupError.NewerVersion,
                "header byte $i gave $error",
            )
        }
    }

    @Test
    fun swappedChunksAreDamaged() {
        val file = encrypt(bytes(3 * smallChunk))
        val frame = 4 + smallChunk + 16
        val h = BackupCrypto.HEADER_SIZE
        val swapped = file.copyOf()
        file.copyInto(swapped, h, h + frame, h + 2 * frame)
        file.copyInto(swapped, h + frame, h, h + frame)
        assertEquals(BackupError.Damaged, errorOf(swapped))
    }

    @Test
    fun aRemovedLastChunkIsDamaged() {
        // 48 bytes in 16-byte chunks: two chunks, then a full final chunk written by close().
        val file = encrypt(bytes(3 * smallChunk))
        val frame = 4 + smallChunk + 16
        assertEquals(BackupError.Damaged, errorOf(file.copyOf(file.size - frame)))
        // An empty final chunk exists when the data ends exactly before more arrives.
        val emptyBody = encrypt(ByteArray(0))
        assertEquals(BackupCrypto.HEADER_SIZE + 4 + 16, emptyBody.size)
        assertEquals(BackupError.Damaged, errorOf(emptyBody.copyOf(BackupCrypto.HEADER_SIZE)))
    }

    @Test
    fun appendedBytesAreDamaged() {
        val file = encrypt(bytes(20))
        assertEquals(BackupError.Damaged, errorOf(file + byteArrayOf(0)))
        assertEquals(BackupError.Damaged, errorOf(file + file.copyOfRange(BackupCrypto.HEADER_SIZE, file.size)))
    }

    @Test
    fun aTruncatedChunkIsDamaged() {
        val file = encrypt(bytes(3 * smallChunk))
        assertEquals(BackupError.Damaged, errorOf(file.copyOf(file.size - 3)))
    }

    @Test
    fun wrongPasswordIsReportedAsSuch() {
        val file = encrypt(bytes(40))
        assertEquals(BackupError.WrongPassword, errorOf(file, "correct horsE".toCharArray()))
        assertEquals(BackupError.WrongPassword, errorOf(file, CharArray(0)))
    }

    @Test
    fun notABackup() {
        assertEquals(BackupError.NotABackup, errorOf("measured_at,time_zone,systolic_mmhg\r\n".repeat(5).toByteArray()))
        assertEquals(BackupError.NotABackup, errorOf(ByteArray(0)))
        assertEquals(BackupError.NotABackup, errorOf("BPLOGBAK".toByteArray()))
    }

    @Test
    fun newerContainerVersionIsRefused() {
        val file = encrypt(bytes(20)).also { it[9] = 2 }
        assertEquals(BackupError.NewerVersion, errorOf(file))
    }

    @Test
    fun sameInputTwiceGivesDifferentFiles() {
        val a = encrypt(bytes(40))
        val b = encrypt(bytes(40))
        assertFalse(a.contentEquals(b))
        assertFalse(a.copyOfRange(15, 31).contentEquals(b.copyOfRange(15, 31)), "fresh salt")
        assertFalse(a.copyOfRange(31, 38).contentEquals(b.copyOfRange(31, 38)), "fresh nonce prefix")
    }

    @Test
    fun plaintextIsNotVisibleInTheFile() {
        val marker = "SECRET-NOTE-128/82".toByteArray()
        val file = encrypt(marker + bytes(100) + marker)
        val text = String(file, Charsets.ISO_8859_1)
        assertFalse(text.contains("SECRET-NOTE"))
    }

    @Test
    fun theGivenPasswordArrayIsCleared() {
        val pw = "correct horse".toCharArray()
        BackupCrypto.newSession(pw, random, iterations = fastIterations)
        assertTrue(pw.all { it == '\u0000' }, "password must be cleared after key derivation")
    }

    @Test
    fun decryptingStreamFailsLoudlyNotSilently() {
        val file = encrypt(bytes(3 * smallChunk))
        val changed = file.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        val input = ByteArrayInputStream(changed)
        val header = assertIs<Result.Success<BackupHeader>>(BackupCrypto.readHeader(input)).data
        val keys = assertIs<Result.Success<BackupKeys>>(BackupCrypto.unlock(header, password.copyOf())).data
        assertFailsWith<BackupDamagedException> { BackupCrypto.decryptingStream(input, header, keys).readBytes() }
    }

    @Test
    fun theEncryptingStreamWritesTheHeaderFirst() {
        val file = encrypt(bytes(5))
        assertContentEquals("BPLOGBAK".toByteArray(), file.copyOf(8))
    }

    @Test
    fun keyDerivationMatchesRfc7914TestVector() {
        // RFC 7914 section 11: PBKDF2-HMAC-SHA256, P = "passwd", S = "salt", c = 1, dkLen = 64.
        val expected = (
            "55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc" +
                "49ca9cccf179b645991664b39d77ef317c71b845b1e30bd509112041d3a19783"
            ).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertContentEquals(expected, BackupCrypto.derive("passwd".toCharArray(), "salt".toByteArray(), 1))
    }

    @Test
    fun nonAsciiPasswordsRoundTrip() {
        val pw = "Päßwörd-血圧".toCharArray()
        val file = encrypt(bytes(40), pw.copyOf())
        assertIs<Result.Success<ByteArray>>(decrypt(file, pw.copyOf()))
        assertEquals(BackupError.WrongPassword, errorOf(file, "Passwort-血圧".toCharArray()))
    }
}
