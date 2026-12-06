package dev.bplog.app.domain.backup

import dev.bplog.app.domain.ReadingError
import dev.bplog.app.domain.ReminderError
import dev.bplog.app.domain.model.PhotoRef
import org.junit.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Restored data must pass the same rules as typed data (specs/003-data-backup FR-010, research
 * B8; data-model.md BackupReading, BackupReminder, BackupManifest).
 */
class BackupValidatorTest {

    private val now = Instant.parse("2026-12-06T09:00:00Z")
    private val photo = PhotoRef("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg")

    private fun reading(
        id: Long = 1,
        systolic: Int? = 128,
        diastolic: Int? = 82,
        pulse: Int? = 70,
        measuredAt: String = "2026-11-28T06:42:00Z",
        zoneId: String = "Europe/Berlin",
        arm: String? = "left",
        position: String? = "sitting",
        note: String? = null,
        createdAt: String = "2026-11-28T06:43:00Z",
        updatedAt: String = "2026-11-29T10:00:00Z",
        photo: String? = null,
    ) = BackupReading(id, systolic, diastolic, pulse, measuredAt, zoneId, arm, position, note, createdAt, updatedAt, photo)

    private fun reminder(id: Long = 1, hour: Int = 7, minute: Int = 30, days: List<String> = listOf("monday", "friday"), enabled: Boolean = true) =
        BackupReminder(id, hour, minute, days, enabled)

    private fun content(readings: List<BackupReading> = listOf(reading()), reminders: List<BackupReminder> = listOf(reminder()), photos: Int? = null) =
        BackupContent(
            BackupManifest("1.0", "2026-12-06T08:00:00Z", "0.2.0", readings.size, photos ?: readings.count { it.photo != null }, reminders.size, 0),
            readings,
            reminders,
        )

    private fun problems(c: BackupContent, present: Set<PhotoRef> = emptySet(), at: Instant = now) =
        BackupValidator.validate(c, present, at)

    @Test
    fun aValidBackupHasNoProblems() {
        val c = content(
            readings = listOf(
                reading(1),
                reading(2, systolic = null, diastolic = null, pulse = null, arm = null, position = null, photo = photo.fileName),
            ),
        )
        assertEquals(emptyList(), problems(c, setOf(photo)))
    }

    @Test
    fun readingRulesAreTheSameAsForTypedReadingsAndNameTheLocalTime() {
        val result = problems(content(listOf(reading(systolic = 300))))
        assertEquals(listOf<BackupProblem>(BackupProblem.InvalidReading("2026-11-28 07:42", ReadingError.SystolicOutOfRange(60, 260))), result)
    }

    @Test
    fun boundaries() {
        assertTrue(problems(content(listOf(reading(systolic = 60, diastolic = 30, pulse = 30)))).isEmpty())
        assertTrue(problems(content(listOf(reading(systolic = 260, diastolic = 159, pulse = 220)))).isEmpty())
        assertEquals(1, problems(content(listOf(reading(systolic = 59, diastolic = 30)))).size)
        assertEquals(1, problems(content(listOf(reading(pulse = 221)))).size)
        assertEquals(listOf<BackupProblem>(BackupProblem.InvalidReading("2026-11-28 07:42", ReadingError.NoteTooLong(500))), problems(content(listOf(reading(note = "x".repeat(501))))))
        assertTrue(problems(content(listOf(reading(note = "x".repeat(500))))).isEmpty())
    }

    @Test
    fun withoutAPhotoBothValuesAreRequired() {
        val result = problems(content(listOf(reading(systolic = 131, diastolic = null))))
        assertEquals(listOf<BackupProblem>(BackupProblem.InvalidReading("2026-11-28 07:42", ReadingError.DiastolicRequired)), result)
    }

    @Test
    fun aPhotoThatIsNotInTheBackupIsAProblem() {
        val c = content(listOf(reading(systolic = null, diastolic = null, photo = photo.fileName)))
        val result = problems(c, present = emptySet())
        assertTrue(BackupProblem.InvalidReadingField("2026-11-28 07:42", "photo") in result, "$result")
        assertTrue(problems(content(listOf(reading(photo = "../x.jpg"))), emptySet()).any { it is BackupProblem.InvalidReadingField && it.field == "photo" })
    }

    @Test
    fun futureTimeUsesTheRestoringPhonesClockWithTolerance() {
        val at = Instant.parse("2026-11-28T06:42:00Z")
        assertTrue(problems(content(listOf(reading())), at = at.minusSeconds(59)).isEmpty())
        assertEquals(
            listOf<BackupProblem>(BackupProblem.InvalidReading("2026-11-28 07:42", ReadingError.MeasuredInFuture)),
            problems(content(listOf(reading())), at = at.minusSeconds(61)),
        )
    }

    @Test
    fun fieldsThatDontParseAreProblems() {
        fun field(r: BackupReading) = problems(content(listOf(r))).filterIsInstance<BackupProblem.InvalidReadingField>().map { it.field }
        assertEquals(listOf("measuredAt"), field(reading(measuredAt = "yesterday")))
        assertEquals(listOf("zoneId"), field(reading(zoneId = "Mars/Olympus")))
        assertEquals(listOf("arm"), field(reading(arm = "middle")))
        assertEquals(listOf("position"), field(reading(position = "upside-down")))
        assertEquals(listOf("createdAt"), field(reading(createdAt = "2026-11-30T00:00:00Z", updatedAt = "2026-11-29T00:00:00Z")))
        assertEquals(listOf("id"), field(reading(id = 0)))
    }

    @Test
    fun duplicateIdsAreProblems() {
        val result = problems(content(listOf(reading(5), reading(5, measuredAt = "2026-11-27T06:42:00Z")), listOf(reminder(2), reminder(2))))
        assertEquals(2, result.count { it is BackupProblem.DuplicateId })
    }

    @Test
    fun reminderRules() {
        assertEquals(
            listOf<BackupProblem>(BackupProblem.InvalidReminder("24:00", ReminderError.InvalidTime)),
            problems(content(reminders = listOf(reminder(hour = 24, minute = 0)))),
        )
        assertEquals(
            listOf<BackupProblem>(BackupProblem.InvalidReminder("07:30", ReminderError.NoDaysSelected)),
            problems(content(reminders = listOf(reminder(days = emptyList())))),
        )
        assertEquals(
            listOf<BackupProblem>(BackupProblem.InvalidReminderField("07:30", "days")),
            problems(content(reminders = listOf(reminder(days = listOf("monday", "funday"))))),
        )
        assertEquals(
            listOf<BackupProblem>(BackupProblem.InvalidReminderField("07:30", "days")),
            problems(content(reminders = listOf(reminder(days = listOf("monday", "monday"))))),
        )
        assertTrue(problems(content(reminders = listOf(reminder(hour = 0, minute = 0), reminder(2, hour = 23, minute = 59)))).isEmpty())
    }

    @Test
    fun countsMustMatchTheManifest() {
        val c = content().let { it.copy(manifest = it.manifest.copy(readingCount = 3, reminderCount = 0, photoCount = 1)) }
        val result = problems(c)
        assertEquals(
            listOf("readings", "reminders", "photos"),
            result.filterIsInstance<BackupProblem.CountMismatch>().map { it.what },
        )
    }

    @Test
    fun extraPhotosThatNoReadingUsesAreAProblem() {
        val result = problems(content(), present = setOf(photo))
        assertTrue(result.any { it is BackupProblem.CountMismatch && it.what == "photos" }, "$result")
    }

    @Test
    fun everyProblemIsReported() {
        val result = problems(content(listOf(reading(1, systolic = 300), reading(2, pulse = 10)), listOf(reminder(hour = 25))))
        assertEquals(3, result.size)
    }
}
