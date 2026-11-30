package dev.bplog.app.ui.util

import dev.bplog.app.R
import dev.bplog.app.domain.PhotoError
import dev.bplog.app.domain.ReadingError
import dev.bplog.app.domain.ReminderError
import dev.bplog.app.domain.model.ExportError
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
