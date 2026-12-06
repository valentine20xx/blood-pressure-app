package dev.bplog.app

import android.content.Context
import dev.bplog.app.data.DeviceDataWiper
import dev.bplog.app.data.RoomReadingDataSource
import dev.bplog.app.data.RoomReminderDataSource
import dev.bplog.app.data.db.BpDatabase
import dev.bplog.app.data.backup.AndroidBackupRepository
import dev.bplog.app.data.photo.FilePhotoStore
import dev.bplog.app.domain.backup.BackupRepository
import dev.bplog.app.domain.PhotoStore
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.time.Duration
import dev.bplog.app.domain.DataWiper
import dev.bplog.app.domain.ExportFileStore
import dev.bplog.app.export.AndroidExportFileStore
import dev.bplog.app.domain.ReadingLocalDataSource
import dev.bplog.app.data.report.AndroidReportExporter
import dev.bplog.app.domain.report.ReportExporter
import dev.bplog.app.domain.ReminderLocalDataSource
import dev.bplog.app.domain.ReminderScheduler
import dev.bplog.app.reminders.AndroidReminderScheduler
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Hand-written dependency container (research R2): no DI framework. */
class AppContainer(context: Context) {

    /** Current time, truncated to seconds (seconds precision is all the app shows or exports). */
    val clock: () -> Instant = { Instant.now().truncatedTo(ChronoUnit.SECONDS) }

    /** The device's current time zone. */
    val zone: () -> ZoneId = { ZoneId.systemDefault() }

    /** App cache folder (temporary files only, e.g. debug sample images). */
    val cacheDir: File = context.cacheDir

    val database: BpDatabase by lazy { BpDatabase.build(context) }

    val readingDataSource: ReadingLocalDataSource by lazy { RoomReadingDataSource(database.readingDao()) }

    val reminderDataSource: ReminderLocalDataSource by lazy { RoomReminderDataSource(database.reminderDao()) }

    val reminderScheduler: ReminderScheduler by lazy {
        AndroidReminderScheduler(context, reminderDataSource, clock, zone)
    }

    val deviceDataWiper: DeviceDataWiper by lazy {
        DeviceDataWiper(database, context).apply {
            // Runs before the tables are cleared, while the reminder ids are still known.
            addCleanup { reminderScheduler.cancelAll() }
        }
    }

    val dataWiper: DataWiper get() = deviceDataWiper

    val exportFileStore: ExportFileStore by lazy { AndroidExportFileStore(context) }

    /** Photos of the monitor display (feature 002, research P4). */
    val photoStore: PhotoStore by lazy { FilePhotoStore(context) }

    /** Back up & restore (feature 003). */
    val backupRepository: BackupRepository by lazy {
        AndroidBackupRepository(context, database, reminderScheduler, clock, appVersion = appVersion(context))
    }

    /** PDF reports (feature 004). */
    val reportExporter: ReportExporter by lazy { AndroidReportExporter(context) }

    /** Deletes reports left in the share folder (004 FR-021). */
    fun cleanReportLeftovers() {
        appScope.launch { reportExporter.cleanOld() }
    }

    /** Work that outlives a screen, such as the photo orphan sweep. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Deletes photo files that no reading uses and that are older than a day, left behind by a
     * crash or process death between steps (research P9). The day keeps a restored draft safe.
     */
    /** Deletes old shared backups and abandoned restore staging (003 research B11). */
    fun cleanBackupLeftovers() {
        appScope.launch { backupRepository.cleanLeftovers() }
    }

    private fun appVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    fun sweepOrphanPhotos() {
        appScope.launch {
            val refs = readingDataSource.photoRefs()
            if (refs is Result.Success) photoStore.deleteOrphans(refs.data, clock().minus(Duration.ofHours(24)))
        }
    }
}
