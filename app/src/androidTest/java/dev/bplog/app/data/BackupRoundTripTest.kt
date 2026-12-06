package dev.bplog.app.data

import android.net.Uri
import android.app.PendingIntent
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.data.backup.AndroidBackupRepository
import dev.bplog.app.data.db.BpDatabase
import dev.bplog.app.data.db.ReminderEntity
import dev.bplog.app.data.db.toReading
import dev.bplog.app.data.db.toReadingEntity
import dev.bplog.app.domain.backup.BackupArchive
import dev.bplog.app.domain.backup.BackupContent
import dev.bplog.app.domain.backup.BackupCrypto
import dev.bplog.app.domain.backup.BackupError
import dev.bplog.app.domain.backup.BackupHeader
import dev.bplog.app.domain.backup.BackupKeys
import dev.bplog.app.domain.backup.BackupStats
import dev.bplog.app.domain.backup.RestoreResult
import dev.bplog.app.domain.backup.StagedRestore
import dev.bplog.app.domain.backup.toReading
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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Backups made by the real repository from a real database and real photo files
 * (specs/003-data-backup user story 1, SC-003 first half). Uses a low key-derivation iteration
 * count so the test is quick; the format is otherwise exactly what users get.
 */
@RunWith(AndroidJUnit4::class)
class BackupRoundTripTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(context.cacheDir, "backup-round-trip-test")
    private val photos = File(root, "photos")
    private val target = File(root, "out.bplog")
    private val now = Instant.parse("2026-12-06T09:00:00Z")
    private lateinit var db: BpDatabase
    private lateinit var repository: AndroidBackupRepository
    private lateinit var scheduler: AndroidReminderScheduler
    private val password = "correct horse battery"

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
            clock = { now },
            appVersion = "0.2.0-test",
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

    private fun photo(): PhotoRef {
        val ref = PhotoRef("${UUID.randomUUID()}.jpg")
        TestImages.jpeg(photos, name = ref.fileName, width = 400, height = 300, withGpsAndDevice = false)
        return ref
    }

    private fun reading(i: Int, systolic: Int?, diastolic: Int?, photo: PhotoRef? = null, zone: String = "Europe/Berlin") = Reading(
        systolic = systolic, diastolic = diastolic, pulse = if (i % 2 == 0) 70 else null,
        measuredAt = now.minusSeconds(3600L * i), zoneId = ZoneId.of(zone),
        arm = if (i % 3 == 0) Arm.RIGHT else null, position = if (i % 2 == 0) Position.SITTING else null,
        note = if (i == 1) "after coffee, \"calm\"\nline 2" else null,
        createdAt = now.minusSeconds(3600L * i - 30), updatedAt = now.minusSeconds(60), photo = photo,
    )

    private suspend fun seed(): List<Reading> {
        val dao = db.readingDao()
        listOf(
            reading(1, 128, 82),
            reading(2, null, null, photo()),
            reading(3, 131, null, photo(), zone = "America/New_York"),
            reading(4, 142, 88, photo(), zone = "Asia/Tokyo"),
            reading(5, 118, 76),
        ).forEach { dao.insert(it.toReadingEntity()) }
        db.reminderDao().insert(ReminderEntity(hour = 7, minute = 30, daysOfWeek = 0b1111111, enabled = true))
        db.reminderDao().insert(ReminderEntity(hour = 21, minute = 0, daysOfWeek = 0b0011111, enabled = false))
        return dao.getAll().map { it.toReading() }
    }

    /** Decrypts and unpacks [file]; returns the content and the photo bytes. */
    private fun open(file: File, pw: String = password): Pair<BackupContent, Map<PhotoRef, ByteArray>> {
        file.inputStream().use { input ->
            val header = assertIs<Result.Success<BackupHeader>>(BackupCrypto.readHeader(input)).data
            val keys = assertIs<Result.Success<BackupKeys>>(BackupCrypto.unlock(header, pw.toCharArray())).data
            val saved = mutableMapOf<PhotoRef, ByteArray>()
            val content = BackupArchive.read(BackupCrypto.decryptingStream(input, header, keys)) { ref, data -> saved[ref] = data.readBytes() }
            return assertIs<Result.Success<BackupContent>>(content).data to saved
        }
    }

    @Test
    fun backupHoldsEveryReadingReminderAndPhotoByte() = runTest {
        val stored = seed()
        val pw = password.toCharArray()
        val progress = mutableListOf<Pair<Int, Int>>()

        val stats = repository.createBackup(Uri.fromFile(target).toString(), pw) { d, t -> progress += d to t }

        assertEquals(BackupStats(readings = 5, photos = 3, reminders = 2, photosMissing = 0), assertIs<Result.Success<BackupStats>>(stats).data)
        assertTrue(pw.all { it == '\u0000' }, "the password is cleared")
        assertEquals(3 to 3, progress.last())
        assertContentEquals("BPLOGBAK".toByteArray(), target.readBytes().copyOf(8))

        val (content, savedPhotos) = open(target)
        assertEquals(stored.sortedBy { it.id }, content.readings.map { it.toReading() }.sortedBy { it.id })
        assertEquals(listOf(7 to 30, 21 to 0), content.reminders.map { it.hour to it.minute })
        assertEquals(now.toString(), content.manifest.createdAt)
        assertEquals("0.2.0-test", content.manifest.appVersion)
        stored.mapNotNull { it.photo }.forEach { ref ->
            assertContentEquals(File(photos, ref.fileName).readBytes(), savedPhotos.getValue(ref), "photo ${ref.fileName}")
        }
    }

    @Test
    fun aMissingPhotoIsCountedAndTheRestIsBackedUp() = runTest {
        val stored = seed()
        val lost = stored.first { it.systolic == 142 }.photo!!
        File(photos, lost.fileName).delete()

        val stats = repository.createBackup(Uri.fromFile(target).toString(), password.toCharArray()) { _, _ -> }

        assertEquals(BackupStats(readings = 5, photos = 2, reminders = 2, photosMissing = 1), assertIs<Result.Success<BackupStats>>(stats).data)
        val (content, _) = open(target)
        assertEquals(null, content.readings.single { it.systolic == 142 }.photo)
    }

    @Test
    fun nothingToBackUpWritesNoFile() = runTest {
        val result = repository.createBackup(Uri.fromFile(target).toString(), password.toCharArray()) { _, _ -> }
        assertEquals(BackupError.NothingToBackUp, assertIs<Result.Error<BackupError>>(result).error)
        assertTrue(!target.exists() || target.length() == 0L)
    }

    @Test
    fun aFailedBackupLeavesNoHalfWrittenFile() = runTest {
        seed()
        // The target's folder doesn't exist, so opening it fails.
        val nowhere = File(root, "missing-dir/out.bplog")
        val result = repository.createBackup(Uri.fromFile(nowhere).toString(), password.toCharArray()) { _, _ -> }
        assertIs<Result.Error<BackupError>>(result)
        assertTrue(!nowhere.exists())
    }

    @Test
    fun shareFileIsWrittenToTheShareFolderAndOldOnesAreCleaned() = runTest {
        seed()
        val shared = repository.createShareFile("bp-log-backup_2026-12-06.bplog", password.toCharArray()) { _, _ -> }
        val uri = assertIs<Result.Success<dev.bplog.app.domain.backup.SharedBackup>>(shared).data.uri
        assertTrue(uri.startsWith("content://${context.packageName}.fileprovider/"), uri)
        val file = File(File(context.cacheDir, DeviceDataWiper.BACKUP_SHARE_DIR), "bp-log-backup_2026-12-06.bplog")
        assertTrue(file.exists())
        open(file)

        repository.cleanLeftovers()
        assertTrue(!file.exists())
    }

    // --- Restore (user story 2; research B7; SC-003, SC-004) ---

    private fun alarmExists(id: Long) =
        AndroidReminderScheduler.alarmIntent(context, id, PendingIntent.FLAG_NO_CREATE) != null

    private fun photoFiles(): Map<String, ByteArray> =
        photos.listFiles().orEmpty().filter { it.isFile }.associate { it.name to it.readBytes() }

    private suspend fun state() = Triple(
        db.readingDao().getAll().map { it.toReading() },
        db.reminderDao().getAll(),
        photoFiles().mapValues { it.value.toList() },
    )

    private suspend fun backup(file: File = target): File {
        assertIs<Result.Success<BackupStats>>(repository.createBackup(Uri.fromFile(file).toString(), password.toCharArray()) { _, _ -> })
        return file
    }

    private suspend fun restore(file: File, pw: String = password): Result<RestoreResult, BackupError> {
        val uri = Uri.fromFile(file).toString()
        val check = repository.checkFile(uri)
        if (check is Result.Error) return check
        val staged = when (val s = repository.stage(uri, pw.toCharArray()) { _, _ -> }) {
            is Result.Error -> return s
            is Result.Success -> s.data
        }
        return repository.commit(staged)
    }

    private suspend fun clearAll() {
        scheduler.cancelAll()
        db.clearAllTables()
        photos.listFiles()?.forEach { it.delete() }
    }

    @Test
    fun backupDeleteAllRestoreGivesBackIdenticalData() = runTest {
        val stored = seed()
        val reminders = db.reminderDao().getAll()
        val photoBytes = photoFiles()
        backup()
        clearAll()

        val result = assertIs<Result.Success<RestoreResult>>(restore(target)).data

        assertEquals(RestoreResult(readings = 5, photos = 3, reminders = 2, hasEnabledReminder = true), result)
        assertEquals(stored.sortedBy { it.id }, db.readingDao().getAll().map { it.toReading() }.sortedBy { it.id })
        assertEquals(reminders, db.reminderDao().getAll())
        assertEquals(photoBytes.keys, photoFiles().keys)
        photoBytes.forEach { (name, bytes) -> assertContentEquals(bytes, photoFiles().getValue(name), name) }
        assertTrue(alarmExists(reminders.first { it.enabled }.id), "enabled reminder rescheduled")
        assertFalse(alarmExists(reminders.first { !it.enabled }.id), "disabled reminder has no alarm")
        assertFalse(File(context.noBackupFilesDir, DeviceDataWiper.RESTORE_STAGING_DIR).listFiles().orEmpty().any(), "staging removed")
    }

    @Test
    fun restoringReplacesDifferentDataAndDeletesItsPhotos() = runTest {
        seed()
        backup()
        clearAll()
        val otherPhoto = photo()
        db.readingDao().insert(reading(9, null, null, otherPhoto).toReadingEntity())

        assertIs<Result.Success<RestoreResult>>(restore(target))

        assertEquals(5, db.readingDao().getAll().size)
        assertTrue(db.readingDao().getAll().none { it.photoFileName == otherPhoto.fileName })
        assertFalse(File(photos, otherPhoto.fileName).exists(), "the replaced reading's photo is deleted")
        assertEquals(3, photoFiles().size)
    }

    @Test
    fun restoringTheSameBackupTwiceGivesTheSameResult() = runTest {
        seed()
        backup()
        assertIs<Result.Success<RestoreResult>>(restore(target))
        val once = state()
        assertIs<Result.Success<RestoreResult>>(restore(target))
        assertEquals(once, state())
    }

    @Test
    fun refusedFilesChangeNothing() = runTest {
        seed()
        backup()
        val before = state()
        val bytes = target.readBytes()

        assertEquals(BackupError.WrongPassword, assertIs<Result.Error<BackupError>>(restore(target, "not the password")).error)

        val damaged = File(root, "damaged.bplog").apply { writeBytes(bytes.copyOf().also { it[it.size / 2] = (it[it.size / 2].toInt() xor 1).toByte() }) }
        assertEquals(BackupError.Damaged, assertIs<Result.Error<BackupError>>(restore(damaged)).error)

        val truncated = File(root, "truncated.bplog").apply { writeBytes(bytes.copyOf(bytes.size - 10)) }
        assertEquals(BackupError.Damaged, assertIs<Result.Error<BackupError>>(restore(truncated)).error)

        val csv = File(root, "export.csv").apply { writeText("measured_at,time_zone,systolic_mmhg\r\n2026-11-28T07:42:00+01:00,Europe/Berlin,128\r\n") }
        assertEquals(BackupError.NotABackup, assertIs<Result.Error<BackupError>>(restore(csv)).error)

        val newer = File(root, "newer.bplog").apply { writeBytes(bytes.copyOf().also { it[9] = 2 }) }
        assertEquals(BackupError.NewerVersion, assertIs<Result.Error<BackupError>>(restore(newer)).error)

        assertEquals(before, state())
    }

    @Test
    fun anInterruptedRestoreLeavesTheOldDataAndAlarms() = runTest {
        seed()
        backup()
        clearAll()
        val oldPhoto = photo()
        db.readingDao().insert(reading(9, null, null, oldPhoto).toReadingEntity())
        db.reminderDao().insert(ReminderEntity(id = 40, hour = 6, minute = 15, daysOfWeek = 0b1111111, enabled = true))
        scheduler.rescheduleAll()
        val before = Pair(db.readingDao().getAll().map { it.toReading() }, db.reminderDao().getAll())

        repository.failBeforeDatabaseForTest = true
        val result = restore(target)

        assertIs<Result.Error<BackupError>>(result)
        assertEquals(before, Pair(db.readingDao().getAll().map { it.toReading() }, db.reminderDao().getAll()))
        assertTrue(File(photos, oldPhoto.fileName).exists(), "old photo kept")
        assertTrue(alarmExists(40), "old reminder's alarm is back")
        repository.cleanLeftovers()
        assertFalse(File(context.noBackupFilesDir, DeviceDataWiper.RESTORE_STAGING_DIR).exists())
    }

    @Test
    fun cancellingAStagedRestoreChangesNothing() = runTest {
        seed()
        backup()
        val before = state()
        val staged = assertIs<Result.Success<StagedRestore>>(repository.stage(Uri.fromFile(target).toString(), password.toCharArray()) { _, _ -> }).data
        repository.discard(staged)
        assertEquals(before, state())
        assertFalse(File(context.noBackupFilesDir, DeviceDataWiper.RESTORE_STAGING_DIR).listFiles().orEmpty().any())
    }
}
