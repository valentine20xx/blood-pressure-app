package dev.bplog.app

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.bplog.app.data.photo.FilePhotoStore
import dev.bplog.app.debug.DebugTools
import dev.bplog.app.domain.backup.BackupStats
import dev.bplog.app.domain.backup.RestoreResult
import dev.bplog.app.domain.backup.StagedRestore
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * specs/003-data-backup SC-002: 10,000 readings, 1,000 of them with photos, are backed up
 * within 60 s and restored within 120 s. Uses the app's real repository with the production
 * key-derivation count (600,000).
 */
@RunWith(AndroidJUnit4::class)
class BackupPerformanceTest {

    private val app get() = ApplicationProvider.getApplicationContext<BpLogApplication>()
    private val container get() = app.container
    private val file by lazy { File(app.cacheDir, "backup-performance-test.bplog") }

    @Before
    fun seed() = runBlocking {
        container.database.clearAllTables()
        FilePhotoStore.photosDir(app).deleteRecursively()
        DebugTools.seed(container, count = 10_000, spanDays = 5_000, withPhotos = true)
    }

    @After
    fun clear() {
        container.database.clearAllTables()
        FilePhotoStore.photosDir(app).deleteRecursively()
        file.delete()
    }

    @Test
    fun tenThousandReadingsBackUpAndRestoreInTime() = runBlocking {
        val repository = container.backupRepository
        val uri = Uri.fromFile(file).toString()

        val backupStart = SystemClock.elapsedRealtime()
        val stats = assertIs<Result.Success<BackupStats>>(repository.createBackup(uri, "performance-test".toCharArray()) { _, _ -> }).data
        val backupMs = SystemClock.elapsedRealtime() - backupStart
        assertEquals(10_000, stats.readings)
        assertEquals(1_000, stats.photos)

        val restoreStart = SystemClock.elapsedRealtime()
        val staged = assertIs<Result.Success<StagedRestore>>(repository.stage(uri, "performance-test".toCharArray()) { _, _ -> }).data
        val restored = assertIs<Result.Success<RestoreResult>>(repository.commit(staged)).data
        val restoreMs = SystemClock.elapsedRealtime() - restoreStart
        assertEquals(10_000, restored.readings)
        assertEquals(1_000, restored.photos)

        Log.i("BackupPerformanceTest", "10,000 readings / 1,000 photos: backup $backupMs ms (${file.length() / 1024} KB), restore $restoreMs ms")
        assertTrue(backupMs <= 60_000, "backup took $backupMs ms")
        assertTrue(restoreMs <= 120_000, "restore took $restoreMs ms")
    }
}
