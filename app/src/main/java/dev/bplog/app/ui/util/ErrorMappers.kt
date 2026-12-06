package dev.bplog.app.ui.util

import dev.bplog.app.R
import dev.bplog.app.domain.PhotoError
import dev.bplog.app.domain.backup.BackupError
import dev.bplog.app.domain.backup.BackupPasswordError
import dev.bplog.app.domain.backup.BackupProblem
import dev.bplog.app.domain.ReadingError
import dev.bplog.app.domain.ReminderError
import dev.bplog.app.domain.model.ExportError
import dev.bplog.app.domain.report.ReportError
import dev.bplog.app.domain.util.DataError

fun DataError.toUiText(): UiText = when (this) {
    DataError.Local.DISK_FULL -> UiText.StringResource(R.string.error_disk_full)
    DataError.Local.NOT_FOUND -> UiText.StringResource(R.string.error_not_found)
    DataError.Local.UNKNOWN -> UiText.StringResource(R.string.error_unknown)
}

fun ReadingError.toUiText(): UiText = when (this) {
    ReadingError.SystolicRequired -> UiText.StringResource(R.string.error_systolic_required)
    is ReadingError.SystolicOutOfRange -> UiText.StringResource(R.string.error_systolic_range, listOf(min, max))
    ReadingError.DiastolicRequired -> UiText.StringResource(R.string.error_diastolic_required)
    is ReadingError.DiastolicOutOfRange -> UiText.StringResource(R.string.error_diastolic_range, listOf(min, max))
    ReadingError.SystolicNotAboveDiastolic -> UiText.StringResource(R.string.error_systolic_not_above_diastolic)
    is ReadingError.PulseOutOfRange -> UiText.StringResource(R.string.error_pulse_range, listOf(min, max))
    ReadingError.MeasuredInFuture -> UiText.StringResource(R.string.error_future_time)
    is ReadingError.NoteTooLong -> UiText.StringResource(R.string.error_note_too_long, listOf(max))
}

fun ExportError.toUiText(): UiText = when (this) {
    ExportError.INVALID_RANGE -> UiText.StringResource(R.string.export_invalid_range)
    ExportError.NOTHING_TO_EXPORT -> UiText.StringResource(R.string.export_nothing)
}

fun ReminderError.toUiText(): UiText = when (this) {
    ReminderError.InvalidTime -> UiText.StringResource(R.string.reminder_invalid_time)
    ReminderError.NoDaysSelected -> UiText.StringResource(R.string.reminder_no_days)
}

/** specs/002-reading-photo data-model.md "PhotoError". */
fun PhotoError.toUiText(): UiText = when (this) {
    PhotoError.Unreadable -> UiText.StringResource(R.string.photo_error_unreadable)
    PhotoError.DiskFull -> UiText.StringResource(R.string.photo_error_disk_full)
    PhotoError.CameraUnavailable -> UiText.StringResource(R.string.photo_error_camera_unavailable)
    PhotoError.Unknown -> UiText.StringResource(R.string.photo_error_unknown)
}

/** specs/003-data-backup data-model.md "BackupError". */
fun BackupError.toUiText(): UiText = when (this) {
    BackupError.NotABackup -> UiText.StringResource(R.string.backup_error_not_a_backup)
    BackupError.NewerVersion -> UiText.StringResource(R.string.backup_error_newer_version)
    BackupError.WrongPassword -> UiText.StringResource(R.string.backup_error_wrong_password)
    BackupError.Damaged -> UiText.StringResource(R.string.backup_error_damaged)
    is BackupError.InvalidContent -> {
        val first = problems.firstOrNull()?.toUiText()
        when {
            first == null -> UiText.StringResource(R.string.backup_error_invalid_content)
            problems.size == 1 -> UiText.StringResource(R.string.backup_error_invalid_one, listOf(first))
            else -> UiText.StringResource(
                R.string.backup_error_invalid_more,
                listOf(first, UiText.PluralResource(R.plurals.backup_more_problems, problems.size - 1, listOf(problems.size - 1))),
            )
        }
    }
    BackupError.NothingToBackUp -> UiText.StringResource(R.string.backup_error_nothing)
    BackupError.DiskFull -> UiText.StringResource(R.string.backup_error_disk_full)
    BackupError.Unknown -> UiText.StringResource(R.string.backup_error_unknown)
}

/** specs/003-data-backup data-model.md "BackupPassword". */
fun BackupPasswordError.toUiText(): UiText = when (this) {
    is BackupPasswordError.TooShort -> UiText.StringResource(R.string.backup_password_too_short, listOf(min))
    BackupPasswordError.Differ -> UiText.StringResource(R.string.backup_password_differ)
}

/** One problem found in a backup (specs/003-data-backup research B8). */
fun BackupProblem.toUiText(): UiText = when (this) {
    is BackupProblem.InvalidReading -> UiText.StringResource(R.string.backup_problem_reading, listOf(subject, error.toUiText()))
    is BackupProblem.InvalidReadingField -> UiText.StringResource(R.string.backup_problem_reading_field, listOf(subject, field))
    is BackupProblem.InvalidReminder -> UiText.StringResource(R.string.backup_problem_reminder, listOf(subject, error.toUiText()))
    is BackupProblem.InvalidReminderField -> UiText.StringResource(R.string.backup_problem_reminder_field, listOf(subject, field))
    is BackupProblem.DuplicateId -> UiText.StringResource(R.string.backup_problem_duplicate, listOf(subject))
    is BackupProblem.CountMismatch -> UiText.StringResource(R.string.backup_problem_count, listOf(what))
}

/** specs/004-pdf-report data-model.md "ReportError". */
fun ReportError.toUiText(): UiText = when (this) {
    ReportError.INVALID_RANGE -> UiText.StringResource(R.string.export_invalid_range)
    ReportError.NOTHING_TO_REPORT -> UiText.StringResource(R.string.report_nothing)
    ReportError.DISK_FULL -> UiText.StringResource(R.string.error_disk_full)
    ReportError.UNKNOWN -> UiText.StringResource(R.string.report_error_unknown)
}
