package dev.bplog.app.domain

import dev.bplog.app.domain.model.ReadingInput
import dev.bplog.app.domain.util.Error
import java.time.Duration
import java.time.Instant

/**
 * A broken validation rule (data-model.md "Validation rules"). Unlike the one-error-per-Result
 * convention, the validator returns all of them at once, as spec FR-004 requires.
 */
sealed interface ReadingError : Error {
    data object SystolicRequired : ReadingError
    data class SystolicOutOfRange(val min: Int, val max: Int) : ReadingError
    data object DiastolicRequired : ReadingError
    data class DiastolicOutOfRange(val min: Int, val max: Int) : ReadingError
    data object SystolicNotAboveDiastolic : ReadingError
    data class PulseOutOfRange(val min: Int, val max: Int) : ReadingError
    data object MeasuredInFuture : ReadingError
    data class NoteTooLong(val max: Int) : ReadingError
}

/**
 * Checks a reading before it is saved (spec FR-004, constitution Principle II). With a photo,
 * systolic and diastolic are optional (specs/002-reading-photo data-model.md "Validation rules").
 * Returns every broken rule so the user sees all problems at once. Never changes values.
 */
object ReadingValidator {
    const val SYSTOLIC_MIN = 60
    const val SYSTOLIC_MAX = 260
    const val DIASTOLIC_MIN = 30
    const val DIASTOLIC_MAX = 160
    const val PULSE_MIN = 30
    const val PULSE_MAX = 220
    const val NOTE_MAX = 500

    /** Allowed clock drift before a time counts as "in the future" (research R6). */
    val FUTURE_TOLERANCE: Duration = Duration.ofSeconds(60)

    fun validate(input: ReadingInput, now: Instant): List<ReadingError> {
        val errors = mutableListOf<ReadingError>()

        val systolic = parseWholeNumber(input.systolic)
        val systolicInRange = systolic != null && systolic in SYSTOLIC_MIN..SYSTOLIC_MAX
        when {
            input.hasPhoto && input.systolic.isBlank() -> Unit
            // With a photo a blank field is fine, so junk is reported as out of range.
            input.hasPhoto && !systolicInRange -> errors += ReadingError.SystolicOutOfRange(SYSTOLIC_MIN, SYSTOLIC_MAX)
            systolic == null -> errors += ReadingError.SystolicRequired
            !systolicInRange -> errors += ReadingError.SystolicOutOfRange(SYSTOLIC_MIN, SYSTOLIC_MAX)
        }

        val diastolic = parseWholeNumber(input.diastolic)
        val diastolicInRange = diastolic != null && diastolic in DIASTOLIC_MIN..DIASTOLIC_MAX
        when {
            input.hasPhoto && input.diastolic.isBlank() -> Unit
            input.hasPhoto && !diastolicInRange -> errors += ReadingError.DiastolicOutOfRange(DIASTOLIC_MIN, DIASTOLIC_MAX)
            diastolic == null -> errors += ReadingError.DiastolicRequired
            !diastolicInRange -> errors += ReadingError.DiastolicOutOfRange(DIASTOLIC_MIN, DIASTOLIC_MAX)
        }

        if (systolicInRange && diastolicInRange && systolic <= diastolic) {
            errors += ReadingError.SystolicNotAboveDiastolic
        }

        if (input.pulse.isNotBlank()) {
            val pulse = parseWholeNumber(input.pulse)
            if (pulse == null || pulse !in PULSE_MIN..PULSE_MAX) {
                errors += ReadingError.PulseOutOfRange(PULSE_MIN, PULSE_MAX)
            }
        }

        if (input.measuredAt.isAfter(now.plus(FUTURE_TOLERANCE))) {
            errors += ReadingError.MeasuredInFuture
        }

        if (input.note.trim().length > NOTE_MAX) {
            errors += ReadingError.NoteTooLong(NOTE_MAX)
        }

        return errors
    }

    /**
     * A photo may only be removed when systolic and diastolic are both filled in, because a
     * reading without a photo needs them (FR-008). Range errors are left to [validate].
     */
    fun canRemovePhoto(input: ReadingInput): Boolean =
        input.systolic.isNotBlank() && input.diastolic.isNotBlank()

    /** Parses a whole number, ignoring surrounding whitespace; null if missing or not an integer. */
    fun parseWholeNumber(text: String): Int? {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || !trimmed.all { it.isDigit() } || trimmed.length > 4) return null
        return trimmed.toInt()
    }
}
