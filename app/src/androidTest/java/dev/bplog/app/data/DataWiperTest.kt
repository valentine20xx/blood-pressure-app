package dev.bplog.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.data.db.BpDatabase
import dev.bplog.app.data.db.ReadingEntity
import dev.bplog.app.data.db.ReminderEntity
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** "Delete all data" (FR-010, data-model.md "Delete all data"). */
@RunWith(AndroidJUnit4::class)
class DataWiperTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: BpDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, BpDatabase::class.java).build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun wipeAllEmptiesBothTablesDeletesExportsAndRunsCleanups() = runTest {
        db.readingDao().insert(
            ReadingEntity(
                systolic = 120, diastolic = 80, pulse = null, measuredAt = 1, zoneId = "UTC",
                arm = null, position = null, note = null, createdAt = 1, updatedAt = 1,
            ),
        )
        db.reminderDao().insert(ReminderEntity(hour = 7, minute = 30, daysOfWeek = 127, enabled = true))
        val exports = File(context.cacheDir, "exports").apply { mkdirs() }
        File(exports, "bp-log_2026-11-01_2026-11-28.csv").writeText("x")
        // Feature 002: reading photos and the camera's temp file (data-model.md "Delete all data").
        val photos = File(context.filesDir, "photos").apply { mkdirs() }
        File(photos, "3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg").writeText("photo")
        val camera = File(context.cacheDir, "camera").apply { mkdirs() }
        File(camera, "capture.jpg").writeText("temp")
        // Feature 003: shared backups and restore staging (FR-017).
        val backupShare = File(context.cacheDir, "backup").apply { mkdirs() }
        File(backupShare, "bp-log-backup_2026-12-06.bplog").writeText("x")
        val staging = File(context.noBackupFilesDir, "restore-staging").apply { mkdirs() }
        File(staging, "readings.json").writeText("[]")
        // Feature 004: shared PDF reports (FR-021).
        val reportShare = File(context.cacheDir, "report").apply { mkdirs() }
        File(reportShare, "bp-log-report_2026-11-01_2026-11-30.pdf").writeText("x")

        var cleanupRan = false
        val wiper = DeviceDataWiper(db, context)
        wiper.addCleanup { cleanupRan = true }
        assertIs<Result.Success<Unit>>(wiper.wipeAll())

        assertTrue(db.readingDao().observeAll().first().isEmpty())
        assertEquals(emptyList(), db.reminderDao().observeAll().first())
        assertFalse(exports.exists())
        assertFalse(photos.exists() && photos.list()!!.isNotEmpty(), "no photo files may remain (SC-007)")
        assertFalse(camera.exists())
        assertFalse(backupShare.exists())
        assertFalse(staging.exists())
        assertFalse(reportShare.exists())
        assertTrue(cleanupRan)
    }
}
