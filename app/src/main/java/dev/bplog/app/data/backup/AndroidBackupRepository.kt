package dev.bplog.app.data.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import android.provider.DocumentsContract
import android.database.sqlite.SQLiteFullException
import androidx.annotation.VisibleForTesting
import dev.bplog.app.data.db.toReadingEntity
import dev.bplog.app.data.db.toReminderEntity
import dev.bplog.app.domain.ReminderScheduler
import dev.bplog.app.domain.backup.BackupContent
import dev.bplog.app.domain.backup.BackupValidator
import dev.bplog.app.domain.backup.RestoreResult
import dev.bplog.app.domain.backup.StagedRestore
import dev.bplog.app.domain.backup.toReading
import dev.bplog.app.domain.backup.toReminder
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.map
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import dev.bplog.app.data.DeviceDataWiper
import dev.bplog.app.data.db.BpDatabase
import dev.bplog.app.data.db.toReading
import dev.bplog.app.data.db.toReminder
import dev.bplog.app.data.photo.FilePhotoStore
import dev.bplog.app.data.safeDbCall
import dev.bplog.app.domain.backup.BackupArchive
import dev.bplog.app.domain.backup.BackupCounts
import dev.bplog.app.domain.backup.BackupCrypto
import dev.bplog.app.domain.backup.BackupError
import dev.bplog.app.domain.backup.BackupRepository
import dev.bplog.app.domain.backup.BackupSnapshot
import dev.bplog.app.domain.backup.BackupStats
import dev.bplog.app.domain.backup.SharedBackup
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.SecureRandom
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext

/**
 * Backups on the device (specs/003-data-backup research B4, B11): reads a consistent snapshot,
 * then streams ZIP → chunked encryption → the user's chosen document, one photo at a time. A
 * failed or cancelled backup deletes its half-written file. Passwords are cleared once used.
 *
 * Restoring (research B7) first decrypts and checks the whole backup in a private staging
 * folder, changing nothing. Only after the user confirms are photos moved in and all rows
 * replaced in one transaction; a failure before that transaction leaves the old data as it was.
 */
class AndroidBackupRepository(
    context: Context,
    private val database: BpDatabase,
    private val reminderScheduler: ReminderScheduler,
    private val clock: () -> Instant,
    private val appVersion: String,
    private val iterations: Int = BackupCrypto.ITERATIONS,
    private val photosDir: File = FilePhotoStore.photosDir(context),
) : BackupRepository {

    private val appContext = context.applicationContext
    private val resolver: ContentResolver = appContext.contentResolver
    private val random = SecureRandom()
    private val shareDir = File(appContext.cacheDir, DeviceDataWiper.BACKUP_SHARE_DIR)
    private val stagingDir = File(appContext.noBackupFilesDir, DeviceDataWiper.RESTORE_STAGING_DIR)

    override suspend fun counts(): Result<BackupCounts, DataError.Local> = safeDbCall {
        database.withTransaction {
            BackupCounts(
                readings = database.readingDao().count(),
                photos = database.readingDao().countWithPhoto(),
                reminders = database.reminderDao().getAll().size,
            )
        }
    }

    override suspend fun createBackup(
        targetUri: String,
        password: CharArray,
        onProgress: (Int, Int) -> Unit,
    ): Result<BackupStats, BackupError> = withContext(Dispatchers.IO) {
        val uri = targetUri.toUri()
        try {
            val snapshot = snapshot() ?: return@withContext Result.Error(BackupError.Unknown)
            if (snapshot.readings.isEmpty() && snapshot.reminders.isEmpty()) {
                return@withContext Result.Error(BackupError.NothingToBackUp)
            }
            val out = resolver.openOutputStream(uri, "wt") ?: return@withContext Result.Error(BackupError.Unknown)
            Result.Success(write(out, snapshot, password, onProgress))
        } catch (e: CancellationException) {
            deleteDocument(uri)
            throw e
        } catch (e: IOException) {
            deleteDocument(uri)
            Result.Error(e.toBackupError())
        } catch (e: SecurityException) {
            deleteDocument(uri)
            Result.Error(BackupError.Unknown)
        } finally {
            password.fill('\u0000')
        }
    }

    override suspend fun createShareFile(
        fileName: String,
        password: CharArray,
        onProgress: (Int, Int) -> Unit,
    ): Result<SharedBackup, BackupError> = withContext(Dispatchers.IO) {
        require(!fileName.contains('/')) { "file name only" }
        val file = File(shareDir, fileName)
        try {
            val snapshot = snapshot() ?: return@withContext Result.Error(BackupError.Unknown)
            if (snapshot.readings.isEmpty() && snapshot.reminders.isEmpty()) {
                return@withContext Result.Error(BackupError.NothingToBackUp)
            }
            shareDir.mkdirs()
            val stats = write(file.outputStream(), snapshot, password, onProgress)
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
            Result.Success(SharedBackup(uri.toString(), stats))
        } catch (e: CancellationException) {
            file.delete()
            throw e
        } catch (e: IOException) {
            file.delete()
            Result.Error(e.toBackupError())
        } finally {
            password.fill('\u0000')
        }
    }

    /** Content of staged restores, by staging id; lost with the process, and staging with it. */
    private val stagedContent = ConcurrentHashMap<String, BackupContent>()

    /** Test hook: fail after the photos are moved, before the database is touched (T030). */
    @VisibleForTesting
    internal var failBeforeDatabaseForTest = false

    override suspend fun checkFile(sourceUri: String): EmptyResult<BackupError> = withContext(Dispatchers.IO) {
        try {
            val input = resolver.openInputStream(sourceUri.toUri()) ?: return@withContext Result.Error(BackupError.NotABackup)
            input.use { BackupCrypto.readHeader(it).map { } }
        } catch (e: IOException) {
            Result.Error(BackupError.NotABackup)
        } catch (e: SecurityException) {
            Result.Error(BackupError.NotABackup)
        }
    }

    override suspend fun stage(
        sourceUri: String,
        password: CharArray,
        onProgress: (Int, Int) -> Unit,
    ): Result<StagedRestore, BackupError> = withContext(Dispatchers.IO) {
        val job = coroutineContext
        val id = UUID.randomUUID().toString()
        val dir = File(stagingDir, id)
        val photoDir = File(dir, PHOTOS)
        try {
            val input = resolver.openInputStream(sourceUri.toUri())
                ?: return@withContext Result.Error(BackupError.NotABackup)
            val content = input.buffered(BUFFER_SIZE).use { stream ->
                val header = when (val h = BackupCrypto.readHeader(stream)) {
                    is Result.Error -> return@withContext h
                    is Result.Success -> h.data
                }
                val keys = when (val k = BackupCrypto.unlock(header, password)) {
                    is Result.Error -> return@withContext k
                    is Result.Success -> k.data
                }
                try {
                    photoDir.mkdirs()
                    var saved = 0
                    val read = BackupArchive.read(BackupCrypto.decryptingStream(stream, header, keys)) { photo, data ->
                        job.ensureActive()
                        File(photoDir, photo.fileName).outputStream().use { data.copyTo(it) }
                        onProgress(++saved, 0)
                    }
                    when (read) {
                        is Result.Error -> {
                            dir.deleteRecursively()
                            return@withContext read
                        }
                        is Result.Success -> read.data
                    }
                } finally {
                    keys.clear()
                }
            }
            val present = photoDir.listFiles().orEmpty().mapNotNullTo(HashSet()) { PhotoRef.parse(it.name) }
            val problems = BackupValidator.validate(content, present, clock())
            if (problems.isNotEmpty()) {
                dir.deleteRecursively()
                return@withContext Result.Error(BackupError.InvalidContent(problems))
            }
            stagedContent[id] = content
            Result.Success(
                StagedRestore(
                    id = id,
                    createdAt = Instant.parse(content.manifest.createdAt),
                    backup = BackupCounts(content.readings.size, present.size, content.reminders.size),
                ),
            )
        } catch (e: CancellationException) {
            dir.deleteRecursively()
            throw e
        } catch (e: IOException) {
            dir.deleteRecursively()
            Result.Error(e.toBackupError())
        } catch (e: java.time.format.DateTimeParseException) {
            dir.deleteRecursively()
            Result.Error(BackupError.Damaged)
        } finally {
            password.fill('\u0000')
        }
    }

    override suspend fun commit(staged: StagedRestore): Result<RestoreResult, BackupError> = withContext(Dispatchers.IO) {
        val content = stagedContent.remove(staged.id) ?: return@withContext Result.Error(BackupError.Unknown)
        val dir = File(stagingDir, staged.id)
        val readings = content.readings.map { it.toReading().toReadingEntity() }
        val reminders = content.reminders.map { it.toReminder().toReminderEntity() }
        // 1. No alarm may fire for a reminder that is about to be replaced.
        reminderScheduler.cancelAll()
        try {
            // 2. Photos in by rename (same file system). A name that exists is the same photo.
            photosDir.mkdirs()
            File(dir, PHOTOS).listFiles().orEmpty().forEach { file ->
                val target = File(photosDir, file.name)
                if (!file.renameTo(target)) {
                    target.delete()
                    if (!file.renameTo(target)) throw IOException("could not move ${file.name}")
                }
            }
            if (failBeforeDatabaseForTest) throw IOException("test: failing before the database")
            // 3. All rows in one transaction: either all old or all new.
            database.withTransaction {
                database.readingDao().deleteAll()
                database.reminderDao().deleteAll()
                database.readingDao().insertAll(readings)
                database.reminderDao().insertAll(reminders)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // The old data is unchanged; give its reminders their alarms back.
            reminderScheduler.rescheduleAll()
            dir.deleteRecursively()
            return@withContext Result.Error(
                when (e) {
                    is IOException -> e.toBackupError()
                    is SQLiteFullException -> BackupError.DiskFull
                    else -> BackupError.Unknown
                },
            )
        }
        // 4. Photos of the replaced readings are no longer used.
        val keep = readings.mapNotNullTo(HashSet()) { it.photoFileName }
        photosDir.listFiles().orEmpty().forEach { if (it.name !in keep) it.delete() }
        // 5. Alarms for the restored reminders, then 6. staging away.
        reminderScheduler.rescheduleAll()
        dir.deleteRecursively()
        Result.Success(
            RestoreResult(
                readings = readings.size,
                photos = keep.size,
                reminders = reminders.size,
                hasEnabledReminder = reminders.any { it.enabled },
            ),
        )
    }

    override suspend fun discard(staged: StagedRestore) {
        stagedContent.remove(staged.id)
        withContext(Dispatchers.IO) { File(stagingDir, staged.id).deleteRecursively() }
    }

    override suspend fun cleanLeftovers() {
        withContext(Dispatchers.IO) {
            shareDir.deleteRecursively()
            // Only abandoned staging: a restore waiting for confirmation in this process stays.
            stagingDir.listFiles().orEmpty().forEach { if (!stagedContent.containsKey(it.name)) it.deleteRecursively() }
            if (stagingDir.list().isNullOrEmpty()) stagingDir.delete()
        }
    }

    /** All readings and reminders, read in one transaction so the backup is consistent. */
    private suspend fun snapshot(): BackupSnapshot? {
        val result = safeDbCall {
            database.withTransaction {
                BackupSnapshot(
                    readings = database.readingDao().getAll().map { it.toReading() },
                    reminders = database.reminderDao().getAll().map { it.toReminder() },
                )
            }
        }
        return (result as? Result.Success)?.data
    }

    /** ZIP → encryption → [out]; closes [out]. Clears [password] and the key. */
    private suspend fun write(
        out: OutputStream,
        snapshot: BackupSnapshot,
        password: CharArray,
        onProgress: (Int, Int) -> Unit,
    ): BackupStats {
        val context = coroutineContext
        val session = BackupCrypto.newSession(password, random, iterations)
        try {
            return BackupCrypto.encryptingStream(BufferedOutputStream(out, BUFFER_SIZE), session).use { encrypted ->
                BackupArchive.write(
                    out = encrypted,
                    snapshot = snapshot,
                    createdAt = clock(),
                    appVersion = appVersion,
                    photoAvailable = { File(photosDir, it.fileName).isFile },
                    openPhoto = { File(photosDir, it.fileName).inputStream() },
                    onProgress = { done, total ->
                        context.ensureActive()
                        onProgress(done, total)
                    },
                )
            }
        } finally {
            session.keys.clear()
        }
    }

    private fun deleteDocument(uri: Uri) {
        try {
            if (uri.scheme == ContentResolver.SCHEME_FILE) {
                uri.path?.let { File(it).delete() }
            } else {
                DocumentsContract.deleteDocument(resolver, uri)
            }
        } catch (e: Exception) {
            // Best effort: the provider may not allow deleting; nothing else can be done here.
        }
    }

    private fun IOException.toBackupError(): BackupError {
        val text = generateSequence<Throwable>(this) { it.cause }.joinToString { it.message.orEmpty() }
        return if ("ENOSPC" in text || "No space" in text) BackupError.DiskFull else BackupError.Unknown
    }

    private companion object {
        const val BUFFER_SIZE = 64 * 1024
        const val PHOTOS = "photos"
    }
}
