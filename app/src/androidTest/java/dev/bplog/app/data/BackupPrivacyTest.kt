package dev.bplog.app.data

import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.data.backup.AndroidBackupRepository
import dev.bplog.app.data.db.BpDatabase
import dev.bplog.app.data.db.ReminderEntity
import dev.bplog.app.data.db.toReading
import dev.bplog.app.data.db.toReadingEntity
import dev.bplog.app.domain.backup.BackupError
import dev.bplog.app.domain.backup.BackupStats
import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.util.Result
import dev.bplog.app.photo.TestImages
import dev.bplog.app.reminders.AndroidReminderScheduler
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * specs/003-data-backup user story 3, SC-007 and contracts/backup-file.md guarantees 1–2: a
 * backup reveals nothing without its password, and any changed byte is refused without
 * touching stored data. Uses real files and the real repository with a low key-derivation
 * count (the count is stored in each file).
 */
@RunWith(AndroidJUnit4::class)
class BackupPrivacyTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(context.cacheDir, "backup-privacy-test")
    private val photos = File(root, "photos")
    private val random = Random(20261206)
    private val zones = listOf("Europe/Berlin", "America/New_York", "Asia/Tokyo", "Australia/Adelaide", "America/Argentina/Buenos_Aires")
    private lateinit var db: BpDatabase
    private lateinit var repository: AndroidBackupRepository
    private lateinit var scheduler: AndroidReminderScheduler

    @Before
    fun setUp() {
        root.deleteRecursively()
        photos.mkdirs()
        db = Room.inMemoryDatabaseBuilder(context, BpDatabase::class.java).build()
        scheduler = AndroidReminderScheduler(context, RoomReminderDataSource(db.reminderDao()), { Instant.now() }, { ZoneId.systemDefault() })
        repository = AndroidBackupRepository(
            context = context,
            database = db,
            reminderScheduler = scheduler,
            clock = { Instant.parse("2026-12-06T09:00:00Z") },
            appVersion = "privacy-test",
            iterations = 1_000,
            photosDir = photos,
        )
    }

    @After
    fun tearDown() = runTest {
        scheduler.cancelAll()
        db.close()
        root.deleteRecursively()
        File(context.noBackupFilesDir, DeviceDataWiper.RESTORE_STAGING_DIR).deleteRecursively()
    }

    private fun randomPassword(): String =
        (1..random.nextInt(8, 33)).map { "abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789-_!äöü".random(random) }.joinToString("")

    /** Seeds random readings (one with a photo) and a reminder; returns the texts that must not leak. */
    private suspend fun seedRandom(): Pair<List<String>, ByteArray> {
        db.clearAllTables()
        photos.listFiles()?.forEach { it.delete() }
        val photo = PhotoRef("${UUID.randomUUID()}.jpg")
        val photoBytes = TestImages.jpeg(photos, name = photo.fileName, width = 240, height = 180, withGpsAndDevice = false).readBytes()
        val secrets = mutableListOf<String>()
        repeat(random.nextInt(1, 6)) { i ->
            val systolic = random.nextInt(100, 200)
            val diastolic = random.nextInt(60, systolic - 10)
            val zone = zones.random(random)
            val note = "NOTE-${UUID.randomUUID()}"
            val at = Instant.parse("2026-11-01T00:00:00Z").plusSeconds(random.nextLong(0, 2_000_000))
            db.readingDao().insert(
                Reading(
                    systolic = systolic, diastolic = diastolic, pulse = random.nextInt(40, 120), measuredAt = at,
                    zoneId = ZoneId.of(zone), arm = Arm.LEFT, position = Position.SITTING, note = note,
                    createdAt = at, updatedAt = at, photo = if (i == 0) photo else null,
                ).toReadingEntity(),
            )
            secrets += listOf("\"systolic\":$systolic", "\"diastolic\":$diastolic", zone, note)
        }
        db.reminderDao().insert(ReminderEntity(hour = 6, minute = 45, daysOfWeek = 0b1111111, enabled = false))
        secrets += listOf("measuredAt", "readings.json", "manifest.json", "photos/", photo.fileName, "JFIF", "Exif", "\"hour\":6")
        return secrets to photoBytes
    }

    private fun ByteArray.indexOf(part: ByteArray): Int {
        outer@ for (i in 0..size - part.size) {
            for (j in part.indices) if (this[i + j] != part[j]) continue@outer
            return i
        }
        return -1
    }

    @Test
    fun aHundredBackupsRevealNothingWithoutThePassword() = runTest {
        repeat(100) { n ->
            val (secrets, photoBytes) = seedRandom()
            val file = File(root, "b$n.bplog")
            val result = repository.createBackup(Uri.fromFile(file).toString(), randomPassword().toCharArray()) { _, _ -> }
            assertIs<Result.Success<BackupStats>>(result, "backup $n")
            val bytes = file.readBytes()
            val body = bytes.copyOfRange(74, bytes.size)
            secrets.forEach { secret ->
                val needle = secret.toByteArray(Charsets.UTF_8)
                if (bytes.indexOf(needle) >= 0) fail("backup $n contains \"$secret\"")
            }
            // A JPEG would show its first bytes (SOI + APP0) or any long run of its data.
            val head = photoBytes.copyOfRange(0, 16)
            val middle = photoBytes.copyOfRange(photoBytes.size / 2, photoBytes.size / 2 + 32)
            assertTrue(body.indexOf(head) < 0, "backup $n contains the photo's first bytes")
            assertTrue(body.indexOf(middle) < 0, "backup $n contains photo data")
            file.delete()
        }
    }

    @Test
    fun aHundredSingleByteChangesAreAllRefusedAndChangeNothing() = runTest {
        seedRandom()
        val password = randomPassword()
        val file = File(root, "original.bplog")
        assertIs<Result.Success<BackupStats>>(repository.createBackup(Uri.fromFile(file).toString(), password.toCharArray()) { _, _ -> })
        val original = file.readBytes()
        // Different data on the phone, which must survive every refused restore.
        db.clearAllTables()
        db.readingDao().insert(
            Reading(
                systolic = 121, diastolic = 79, pulse = null, measuredAt = Instant.parse("2026-12-01T07:00:00Z"),
                zoneId = ZoneId.of("Europe/Berlin"), arm = null, position = null, note = "keep me",
                createdAt = Instant.parse("2026-12-01T07:00:00Z"), updatedAt = Instant.parse("2026-12-01T07:00:00Z"),
            ).toReadingEntity(),
        )
        val before = db.readingDao().getAll().map { it.toReading() }
        val photosBefore = photos.list()!!.toSet()

        val changed = File(root, "changed.bplog")
        repeat(100) { n ->
            val position = random.nextInt(original.size)
            changed.writeBytes(original.copyOf().also { it[position] = (it[position].toInt() xor (1 shl random.nextInt(8))).toByte() })
            val uri = Uri.fromFile(changed).toString()
            val error = when (val check = repository.checkFile(uri)) {
                is Result.Error -> check.error
                is Result.Success -> when (val staged = repository.stage(uri, password.toCharArray()) { _, _ -> }) {
                    is Result.Error -> staged.error
                    is Result.Success -> fail("change $n at byte $position was not detected")
                }
            }
            assertTrue(
                error in setOf(BackupError.WrongPassword, BackupError.Damaged, BackupError.NotABackup, BackupError.NewerVersion),
                "change $n at byte $position gave $error",
            )
        }
        assertEquals(before, db.readingDao().getAll().map { it.toReading() })
        assertEquals(photosBefore, photos.list()!!.toSet())
        assertTrue(File(context.noBackupFilesDir, DeviceDataWiper.RESTORE_STAGING_DIR).listFiles().orEmpty().isEmpty(), "no staging left")
    }

    @Test
    fun manyWrongPasswordsNeverChangeTheFileOrTheData() = runTest {
        seedRandom()
        val file = File(root, "wrong.bplog")
        assertIs<Result.Success<BackupStats>>(repository.createBackup(Uri.fromFile(file).toString(), "the right one".toCharArray()) { _, _ -> })
        val bytes = file.readBytes()
        val before = db.readingDao().getAll().map { it.toReading() }

        repeat(20) {
            val result = repository.stage(Uri.fromFile(file).toString(), randomPassword().toCharArray()) { _, _ -> }
            assertEquals(BackupError.WrongPassword, assertIs<Result.Error<BackupError>>(result).error)
        }

        assertContentEquals(bytes, file.readBytes())
        assertEquals(before, db.readingDao().getAll().map { it.toReading() })
    }
}
