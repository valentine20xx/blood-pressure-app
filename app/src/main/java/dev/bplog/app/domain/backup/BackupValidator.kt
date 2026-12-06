package dev.bplog.app.domain.backup

import dev.bplog.app.domain.ReadingValidator
import dev.bplog.app.domain.ReminderSchedule
import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.model.ReadingInput
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * Checks a backup completely before anything is restored (specs/003-data-backup FR-010,
 * research B8). Readings go through the same [ReadingValidator] as typed readings and reminders
 * through [ReminderSchedule.validate]; nothing is ever corrected (constitution II). Every
 * problem is reported, each naming the item by its local time.
 */
object BackupValidator {

    private val subjectFormat = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
    private val armKeys = Arm.entries.map { it.name.lowercase() }.toSet()
    private val positionKeys = Position.entries.map { it.name.lowercase() }.toSet()
    private val dayKeys = DayOfWeek.entries.associateBy { it.name.lowercase() }

    fun validate(content: BackupContent, photosPresent: Set<PhotoRef>, now: Instant): List<BackupProblem> = buildList {
        val readingIds = HashSet<Long>()
        content.readings.forEach { r -> addAll(validateReading(r, photosPresent, now, readingIds)) }

        val reminderIds = HashSet<Long>()
        content.reminders.forEach { r -> addAll(validateReminder(r, reminderIds)) }

        val manifest = content.manifest
        if (manifest.readingCount != content.readings.size) {
            add(BackupProblem.CountMismatch("readings", manifest.readingCount, content.readings.size))
        }
        if (manifest.reminderCount != content.reminders.size) {
            add(BackupProblem.CountMismatch("reminders", manifest.reminderCount, content.reminders.size))
        }
        val withPhoto = content.readings.count { it.photo != null }
        if (manifest.photoCount != withPhoto || manifest.photoCount != photosPresent.size) {
            add(BackupProblem.CountMismatch("photos", manifest.photoCount, photosPresent.size))
        }
    }

    private fun validateReading(r: BackupReading, photosPresent: Set<PhotoRef>, now: Instant, ids: MutableSet<Long>) = buildList {
        val measuredAt = r.measuredAt.toInstantOrNull()
        val zone = try { ZoneId.of(r.zoneId) } catch (e: DateTimeException) { null }
        val subject = if (measuredAt != null && zone != null) measuredAt.atZone(zone).format(subjectFormat) else r.measuredAt
        fun field(name: String) = add(BackupProblem.InvalidReadingField(subject, name))

        if (r.id <= 0) field("id") else if (!ids.add(r.id)) add(BackupProblem.DuplicateId(subject, r.id))
        if (measuredAt == null) field("measuredAt")
        if (zone == null) field("zoneId")
        if (r.arm != null && r.arm !in armKeys) field("arm")
        if (r.position != null && r.position !in positionKeys) field("position")
        val created = r.createdAt.toInstantOrNull()
        val updated = r.updatedAt.toInstantOrNull()
        if (created == null || updated == null || created.isAfter(updated)) field("createdAt")

        val photo = r.photo?.let { PhotoRef.parse(it) }
        val photoValid = photo != null && photo in photosPresent
        if (r.photo != null && !photoValid) field("photo")

        if (measuredAt != null) {
            val input = ReadingInput(
                systolic = r.systolic?.toString().orEmpty(),
                diastolic = r.diastolic?.toString().orEmpty(),
                pulse = r.pulse?.toString().orEmpty(),
                measuredAt = measuredAt,
                note = r.note.orEmpty(),
                hasPhoto = photoValid,
            )
            ReadingValidator.validate(input, now).forEach { add(BackupProblem.InvalidReading(subject, it)) }
        }
    }

    private fun validateReminder(r: BackupReminder, ids: MutableSet<Long>) = buildList {
        val subject = "%02d:%02d".format(r.hour, r.minute)
        if (r.id <= 0) add(BackupProblem.InvalidReminderField(subject, "id"))
        else if (!ids.add(r.id)) add(BackupProblem.DuplicateId(subject, r.id))
        val days = r.days.mapNotNull { dayKeys[it] }
        if (days.size != r.days.size || days.toSet().size != days.size) {
            add(BackupProblem.InvalidReminderField(subject, "days"))
            return@buildList
        }
        ReminderSchedule.validate(r.hour, r.minute, days.toSet()).forEach { add(BackupProblem.InvalidReminder(subject, it)) }
    }

    private fun String.toInstantOrNull(): Instant? = try {
        Instant.parse(this)
    } catch (e: DateTimeParseException) {
        null
    }
}
