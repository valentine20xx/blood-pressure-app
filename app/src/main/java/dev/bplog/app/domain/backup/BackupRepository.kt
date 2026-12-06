package dev.bplog.app.domain.backup

import dev.bplog.app.domain.ReadingError
import dev.bplog.app.domain.ReminderError
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Error
import dev.bplog.app.domain.util.Result
import java.time.Instant

/**
 * Backing up and restoring all data (specs/003-data-backup contracts/domain-api.md). Implemented
 * in the data layer with SAF streams, files and Room; faked in tests. Passwords are passed as
 * [CharArray] and cleared by the implementation once used (FR-016a).
 */
interface BackupRepository {
    /** What a backup made now would contain. */
    suspend fun counts(): Result<BackupCounts, DataError.Local>

    /** Writes an encrypted backup to the document at [targetUri] (a SAF "save as" result). */
    suspend fun createBackup(
        targetUri: String,
        password: CharArray,
        onProgress: (done: Int, total: Int) -> Unit,
    ): Result<BackupStats, BackupError>

    /** Writes an encrypted backup to a temporary file for the share sheet; returns its share URI. */
    suspend fun createShareFile(
        fileName: String,
        password: CharArray,
        onProgress: (done: Int, total: Int) -> Unit,
    ): Result<SharedBackup, BackupError>

    /** Reads the file's header: NotABackup or NewerVersion end the restore before the password. */
    suspend fun checkFile(sourceUri: String): EmptyResult<BackupError>

    /**
     * Decrypts, unpacks and fully validates the backup into a private staging folder (research
     * B7 steps 1–4). Nothing the user has is changed. Clears [password].
     */
    suspend fun stage(
        sourceUri: String,
        password: CharArray,
        onProgress: (done: Int, total: Int) -> Unit,
    ): Result<StagedRestore, BackupError>

    /** Replaces all data with the staged backup in one step (B7 step 6); on failure, old data stays. */
    suspend fun commit(staged: StagedRestore): Result<RestoreResult, BackupError>

    /** Deletes a staged restore that won't be applied. */
    suspend fun discard(staged: StagedRestore)

    /** Deletes old share files and abandoned restore staging (research B11). */
    suspend fun cleanLeftovers()
}

data class BackupCounts(val readings: Int, val photos: Int, val reminders: Int) {
    val isEmpty: Boolean get() = readings == 0 && reminders == 0
}

/** What a written backup holds (FR-004). */
data class BackupStats(val readings: Int, val photos: Int, val reminders: Int, val photosMissing: Int)

data class SharedBackup(val uri: String, val stats: BackupStats)

/** A checked backup waiting for the user's confirmation (FR-008). */
data class StagedRestore(val id: String, val createdAt: Instant, val backup: BackupCounts)

/** What a restore put back; [hasEnabledReminder] asks for notification permission (FR-012). */
data class RestoreResult(val readings: Int, val photos: Int, val reminders: Int, val hasEnabledReminder: Boolean)

/** Why a backup or restore failed (specs/003-data-backup data-model.md "BackupError"). */
sealed interface BackupError : Error {
    data object NotABackup : BackupError
    data object NewerVersion : BackupError
    data object WrongPassword : BackupError
    data object Damaged : BackupError
    data class InvalidContent(val problems: List<BackupProblem>) : BackupError
    data object NothingToBackUp : BackupError
    data object DiskFull : BackupError
    data object Unknown : BackupError
}

/** One invalid item in a backup; [subject] is the item's local time as written in the file. */
sealed interface BackupProblem {
    data class InvalidReading(val subject: String, val error: ReadingError) : BackupProblem
    data class InvalidReadingField(val subject: String, val field: String) : BackupProblem
    data class InvalidReminder(val subject: String, val error: ReminderError) : BackupProblem
    data class InvalidReminderField(val subject: String, val field: String) : BackupProblem
    data class DuplicateId(val subject: String, val id: Long) : BackupProblem
    data class CountMismatch(val what: String, val expected: Int, val actual: Int) : BackupProblem
}
