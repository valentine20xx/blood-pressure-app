package dev.bplog.app.data

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.room.withTransaction
import dev.bplog.app.data.db.BpDatabase
import dev.bplog.app.data.photo.FilePhotoStore
import dev.bplog.app.domain.DataWiper
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Wipes everything the app keeps on this device (FR-010, data-model.md "Delete all data"):
 * both tables in one transaction, then posted notifications, export files and reading photos. Extra cleanup
 * registered with [addCleanup] runs first, while the data is still there (reminders cancel
 * their alarms, which needs their ids).
 */
class DeviceDataWiper(
    private val database: BpDatabase,
    context: Context,
) : DataWiper {
    private val appContext = context.applicationContext
    private val cleanups = CopyOnWriteArrayList<suspend () -> Unit>()

    fun addCleanup(cleanup: suspend () -> Unit) {
        cleanups += cleanup
    }

    override suspend fun wipeAll(): EmptyResult<DataError.Local> {
        cleanups.forEach { it() }
        val tables = safeDbCall {
            database.withTransaction {
                database.readingDao().deleteAll()
                database.reminderDao().deleteAll()
            }
        }
        if (tables is Result.Error) return tables

        // File deletion blocks, so it runs off the main thread.
        withContext(Dispatchers.IO) {
            NotificationManagerCompat.from(appContext).cancelAll()
            File(appContext.cacheDir, EXPORTS_DIR).deleteRecursively()
            // Feature 002: reading photos and the camera's temporary capture (FR-019, SC-007).
            FilePhotoStore.photosDir(appContext).deleteRecursively()
            FilePhotoStore.cameraDir(appContext).deleteRecursively()
            // Feature 003: shared backup files and restore staging (FR-017).
            File(appContext.cacheDir, BACKUP_SHARE_DIR).deleteRecursively()
            File(appContext.noBackupFilesDir, RESTORE_STAGING_DIR).deleteRecursively()
            // Feature 004: shared PDF reports (FR-021).
            File(appContext.cacheDir, REPORT_SHARE_DIR).deleteRecursively()
        }
        return Result.Success(Unit)
    }

    companion object {
        /** Folder in cacheDir for files shared through the share sheet (research R14). */
        const val EXPORTS_DIR = "exports"

        /** Folder in cacheDir for backups shared through the share sheet (003 research B4). */
        const val BACKUP_SHARE_DIR = "backup"

        /** Folder in noBackupFilesDir where a restore is checked before it is applied (003 B7). */
        const val RESTORE_STAGING_DIR = "restore-staging"

        /** Folder in cacheDir for PDF reports shared through the share sheet (004 research D10). */
        const val REPORT_SHARE_DIR = "report"
    }
}
