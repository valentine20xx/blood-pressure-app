package dev.bplog.app

import android.content.Context
import dev.bplog.app.data.DeviceDataWiper
import dev.bplog.app.data.RoomReadingDataSource
import dev.bplog.app.data.RoomReminderDataSource
import dev.bplog.app.data.db.BpDatabase
import dev.bplog.app.domain.DataWiper
import dev.bplog.app.domain.ExportFileStore
import dev.bplog.app.export.AndroidExportFileStore
import dev.bplog.app.domain.ReadingLocalDataSource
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
}
