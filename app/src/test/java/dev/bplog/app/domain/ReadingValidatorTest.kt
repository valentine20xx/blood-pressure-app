package dev.bplog.app.domain

import dev.bplog.app.domain.ReadingError.DiastolicOutOfRange
import dev.bplog.app.domain.ReadingError.DiastolicRequired
import dev.bplog.app.domain.ReadingError.MeasuredInFuture
import dev.bplog.app.domain.ReadingError.NoteTooLong
import dev.bplog.app.domain.ReadingError.PulseOutOfRange
import dev.bplog.app.domain.ReadingError.SystolicNotAboveDiastolic
import dev.bplog.app.domain.ReadingError.SystolicOutOfRange
import dev.bplog.app.domain.ReadingError.SystolicRequired
import dev.bplog.app.domain.model.ReadingInput
import org.junit.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** data-model.md "Validation rules" for Reading; contracts/domain-api.md required cases. */
class ReadingValidatorTest {

    private val now = Instant.parse("2026-11-28T08:30:00Z")

    private fun input(
        systolic: String = "128",
        diastolic: String = "82",
        pulse: String = "",
        measuredAt: Instant = now,
        note: String = "",
        hasPhoto: Boolean = false,
    ) = ReadingInput(systolic, diastolic, pulse, measuredAt, note, hasPhoto)

    private fun errors(i: ReadingInput) = ReadingValidator.validate(i, now)

    @Test
    fun validReadingWithEmptyOptionalsHasNoErrors() {
        assertTrue(errors(input()).isEmpty())
    }

    @Test
    fun systolicRequiredAndWholeNumber() {
        assertEquals(listOf(SystolicRequired), errors(input(systolic = "")))
        assertEquals(listOf(SystolicRequired), errors(input(systolic = "  ")))
        assertEquals(listOf(SystolicRequired), errors(input(systolic = "12.5")))
        assertEquals(listOf(SystolicRequired), errors(input(systolic = "abc")))
    }

    @Test
    fun systolicBoundaries() {
        val range = SystolicOutOfRange(60, 260)
        assertEquals(listOf(range), errors(input(systolic = "59", diastolic = "40")))
        assertTrue(errors(input(systolic = "60", diastolic = "40")).isEmpty())
        assertTrue(errors(input(systolic = "61", diastolic = "40")).isEmpty())
        assertTrue(errors(input(systolic = "259")).isEmpty())
        assertTrue(errors(input(systolic = "260")).isEmpty())
        assertEquals(listOf(range), errors(input(systolic = "261")))
        assertEquals(listOf(range), errors(input(systolic = "300")))
    }

    @Test
    fun diastolicRequiredAndBoundaries() {
        assertEquals(listOf(DiastolicRequired), errors(input(diastolic = "")))
        val range = DiastolicOutOfRange(30, 160)
        assertEquals(listOf(range), errors(input(diastolic = "29")))
        assertTrue(errors(input(diastolic = "30")).isEmpty())
        assertTrue(errors(input(diastolic = "31")).isEmpty())
        assertTrue(errors(input(systolic = "200", diastolic = "159")).isEmpty())
        assertTrue(errors(input(systolic = "200", diastolic = "160")).isEmpty())
        assertEquals(listOf(range), errors(input(systolic = "200", diastolic = "161")))
    }

    @Test
    fun systolicMustBeAboveDiastolic() {
        assertEquals(listOf(SystolicNotAboveDiastolic), errors(input(systolic = "80", diastolic = "120")))
        assertEquals(listOf(SystolicNotAboveDiastolic), errors(input(systolic = "90", diastolic = "90")))
        assertTrue(errors(input(systolic = "91", diastolic = "90")).isEmpty())
    }

    @Test
    fun relationIsOnlyCheckedWhenBothValuesAreInRange() {
        // 300 is out of range: only the range error is reported, not the relation.
        assertEquals(listOf(SystolicOutOfRange(60, 260)), errors(input(systolic = "300", diastolic = "100")))
        assertEquals(listOf(DiastolicOutOfRange(30, 160)), errors(input(systolic = "150", diastolic = "170")))
    }

    @Test
    fun pulseIsOptionalWithBoundaries() {
        val range = PulseOutOfRange(30, 220)
        assertTrue(errors(input(pulse = "")).isEmpty())
        assertEquals(listOf(range), errors(input(pulse = "29")))
        assertTrue(errors(input(pulse = "30")).isEmpty())
        assertTrue(errors(input(pulse = "31")).isEmpty())
        assertTrue(errors(input(pulse = "219")).isEmpty())
        assertTrue(errors(input(pulse = "220")).isEmpty())
        assertEquals(listOf(range), errors(input(pulse = "221")))
        assertEquals(listOf(range), errors(input(pulse = "7x")))
    }

    @Test
    fun futureTimeHasSixtySecondTolerance() {
        assertTrue(errors(input(measuredAt = now.plusSeconds(59))).isEmpty())
        assertTrue(errors(input(measuredAt = now.plusSeconds(60))).isEmpty())
        assertEquals(listOf(MeasuredInFuture), errors(input(measuredAt = now.plusSeconds(61))))
        assertTrue(errors(input(measuredAt = now.minusSeconds(86_400 * 365L))).isEmpty())
    }

    @Test
    fun noteLengthLimit() {
        assertTrue(errors(input(note = "a".repeat(500))).isEmpty())
        assertEquals(listOf(NoteTooLong(500)), errors(input(note = "a".repeat(501))))
        // Surrounding whitespace is trimmed before counting.
        assertTrue(errors(input(note = "  " + "a".repeat(500) + "\n")).isEmpty())
    }

    @Test
    fun reportsEveryProblemAtOnce() {
        val result = errors(
            input(systolic = "", diastolic = "20", pulse = "300", measuredAt = now.plusSeconds(3600), note = "x".repeat(501)),
        )
        assertEquals(
            listOf(SystolicRequired, DiastolicOutOfRange(30, 160), PulseOutOfRange(30, 220), MeasuredInFuture, NoteTooLong(500)),
            result,
        )
    }

    @Test
    fun numbersMayHaveSurroundingWhitespace() {
        assertTrue(errors(input(systolic = " 128 ", diastolic = "82 ", pulse = " 70")).isEmpty())
    }

    // Feature 002: specs/002-reading-photo data-model.md "Validation rules" (ReadingInput.hasPhoto).

    @Test
    fun withPhotoEveryValueIsOptional() {
        assertTrue(errors(input(systolic = "", diastolic = "", hasPhoto = true)).isEmpty())
        assertTrue(errors(input(systolic = "  ", diastolic = "", pulse = "", hasPhoto = true)).isEmpty())
        assertTrue(errors(input(systolic = "128", diastolic = "", hasPhoto = true)).isEmpty())
        assertTrue(errors(input(systolic = "", diastolic = "82", hasPhoto = true)).isEmpty())
    }

    @Test
    fun withPhotoEnteredValuesAreStillRangeChecked() {
        assertEquals(listOf(SystolicOutOfRange(60, 260)), errors(input(systolic = "300", diastolic = "", hasPhoto = true)))
        assertEquals(listOf(DiastolicOutOfRange(30, 160)), errors(input(systolic = "", diastolic = "20", hasPhoto = true)))
        assertEquals(listOf(PulseOutOfRange(30, 220)), errors(input(systolic = "", diastolic = "", pulse = "10", hasPhoto = true)))
    }

    @Test
    fun withPhotoANonNumberIsOutOfRangeNotRequired() {
        assertEquals(listOf(SystolicOutOfRange(60, 260)), errors(input(systolic = "12a", diastolic = "", hasPhoto = true)))
        assertEquals(listOf(DiastolicOutOfRange(30, 160)), errors(input(diastolic = "8.5", hasPhoto = true)))
    }

    @Test
    fun withPhotoRelationAppliesWhenBothAreEntered() {
        assertEquals(listOf(SystolicNotAboveDiastolic), errors(input(systolic = "80", diastolic = "120", hasPhoto = true)))
    }

    @Test
    fun withPhotoOtherRulesStillApply() {
        assertEquals(
            listOf(MeasuredInFuture, NoteTooLong(500)),
            errors(input(systolic = "", diastolic = "", measuredAt = now.plusSeconds(61), note = "x".repeat(501), hasPhoto = true)),
        )
    }

    @Test
    fun withoutPhotoTheRulesOf001AreUnchanged() {
        assertEquals(listOf(SystolicRequired), errors(input(systolic = "", hasPhoto = false)))
        assertEquals(listOf(SystolicRequired), errors(input(systolic = "12a", hasPhoto = false)))
        assertEquals(listOf(DiastolicRequired), errors(input(diastolic = "", hasPhoto = false)))
    }

    @Test
    fun photoCanBeRemovedOnlyWhenBothValuesAreFilledIn() {
        assertTrue(ReadingValidator.canRemovePhoto(input(systolic = "128", diastolic = "82", hasPhoto = true)))
        // Range errors are caught on save, not here.
        assertTrue(ReadingValidator.canRemovePhoto(input(systolic = "300", diastolic = "82", hasPhoto = true)))
        assertFalse(ReadingValidator.canRemovePhoto(input(systolic = "", diastolic = "82", hasPhoto = true)))
        assertFalse(ReadingValidator.canRemovePhoto(input(systolic = "128", diastolic = "  ", hasPhoto = true)))
        assertFalse(ReadingValidator.canRemovePhoto(input(systolic = "", diastolic = "", hasPhoto = true)))
    }
}
