package dev.bplog.app.fakes

import dev.bplog.app.domain.backup.BackupCounts
import dev.bplog.app.domain.backup.BackupError
import dev.bplog.app.domain.backup.BackupRepository
import dev.bplog.app.domain.backup.BackupStats
import dev.bplog.app.domain.backup.RestoreResult
import dev.bplog.app.domain.backup.SharedBackup
import dev.bplog.app.domain.backup.StagedRestore
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result
import java.time.Instant

/** Scripted [BackupRepository] for ViewModel tests. Keeps the password arrays it was given. */
class FakeBackupRepository : BackupRepository {

    companion object {
        val STAGED = StagedRestore(
            id = "staging-1",
            createdAt = Instant.parse("2026-11-20T18:30:00Z"),
            backup = BackupCounts(readings = 30, photos = 6, reminders = 1),
        )
    }

    var counts = BackupCounts(readings = 25, photos = 5, reminders = 2)
    var backupResult: Result<BackupStats, BackupError> = Result.Success(BackupStats(25, 5, 2, 0))
    var shareResult: Result<SharedBackup, BackupError> =
        Result.Success(SharedBackup("content://dev.bplog.app.fileprovider/backup/b.bplog", BackupStats(25, 5, 2, 0)))

    /** Progress steps reported during a backup. */
    var progress: List<Pair<Int, Int>> = listOf(0 to 5, 5 to 5)

    val targets = mutableListOf<String>()
    val sharedNames = mutableListOf<String>()

    /** Every password array passed in; tests check they were cleared. */
    val passwords = mutableListOf<CharArray>()

    /** The password text at the moment it was passed in. */
    val passwordTexts = mutableListOf<String>()

    var leftoversCleaned = 0

    /** Called right after each progress step, so tests can look at the state at that moment. */
    var afterProgress: () -> Unit = {}

    override suspend fun counts(): Result<BackupCounts, DataError.Local> = Result.Success(counts)

    override suspend fun createBackup(
        targetUri: String,
        password: CharArray,
        onProgress: (Int, Int) -> Unit,
    ): Result<BackupStats, BackupError> {
        targets += targetUri
        record(password)
        progress.forEach { (done, total) ->
            onProgress(done, total)
            afterProgress()
        }
        return backupResult
    }

    override suspend fun createShareFile(
        fileName: String,
        password: CharArray,
        onProgress: (Int, Int) -> Unit,
    ): Result<SharedBackup, BackupError> {
        sharedNames += fileName
        record(password)
        progress.forEach { (done, total) -> onProgress(done, total) }
        return shareResult
    }

    // --- Restore ---

    var checkResult: EmptyResult<BackupError> = Result.Success(Unit)

    /** Results of successive stage() calls; the last one repeats. */
    var stageResults: List<Result<StagedRestore, BackupError>> = listOf(Result.Success(STAGED))
    var commitResult: Result<RestoreResult, BackupError> = Result.Success(RestoreResult(25, 5, 2, hasEnabledReminder = true))

    val checked = mutableListOf<String>()
    val staged = mutableListOf<String>()
    val committed = mutableListOf<StagedRestore>()
    val discarded = mutableListOf<StagedRestore>()

    override suspend fun checkFile(sourceUri: String): EmptyResult<BackupError> {
        checked += sourceUri
        return checkResult
    }

    override suspend fun stage(
        sourceUri: String,
        password: CharArray,
        onProgress: (Int, Int) -> Unit,
    ): Result<StagedRestore, BackupError> {
        record(password)
        val result = stageResults[minOf(staged.size, stageResults.lastIndex)]
        staged += sourceUri
        return result
    }

    override suspend fun commit(staged: StagedRestore): Result<RestoreResult, BackupError> {
        committed += staged
        return commitResult
    }

    override suspend fun discard(staged: StagedRestore) {
        discarded += staged
    }

    override suspend fun cleanLeftovers() {
        leftoversCleaned++
    }

    private fun record(password: CharArray) {
        passwords += password
        passwordTexts += String(password)
        // Like the real repository, the password is cleared once used.
        password.fill('\u0000')
    }
}
