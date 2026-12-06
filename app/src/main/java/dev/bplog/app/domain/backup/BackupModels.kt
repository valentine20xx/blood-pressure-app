package dev.bplog.app.domain.backup

import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.model.Reminder
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/**
 * The JSON content of a backup (specs/003-data-backup data-model.md BackupManifest,
 * BackupReading, BackupReminder). Kept separate from Room entities and domain models so the
 * file format only changes on purpose (research B5). Field names are part of the contract.
 */
@Serializable
data class BackupManifest(
    val contentVersion: String,
    val createdAt: String,
    val appVersion: String,
    val readingCount: Int,
    val photoCount: Int,
    val reminderCount: Int,
    val photosMissing: Int,
) {
    /** The major part of [contentVersion], or null if it isn't "major.minor". */
    val contentMajor: Int?
        get() = contentVersion.split('.').takeIf { it.size == 2 && it[1].toIntOrNull() != null }?.get(0)?.toIntOrNull()

    companion object {
        const val CONTENT_VERSION = "1.0"
        const val CONTENT_MAJOR = 1
    }
}

@Serializable
data class BackupReading(
    val id: Long,
    val systolic: Int?,
    val diastolic: Int?,
    val pulse: Int?,
    val measuredAt: String,
    val zoneId: String,
    val arm: String?,
    val position: String?,
    val note: String?,
    val createdAt: String,
    val updatedAt: String,
    val photo: String?,
)

@Serializable
data class BackupReminder(
    val id: Long,
    val hour: Int,
    val minute: Int,
    val days: List<String>,
    val enabled: Boolean,
)

/** JSON settings for backup content: unknown fields from newer minor versions are ignored. */
internal val backupJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = true
}

fun Reading.toBackupReading(): BackupReading = BackupReading(
    id = id,
    systolic = systolic,
    diastolic = diastolic,
    pulse = pulse,
    measuredAt = measuredAt.toString(),
    zoneId = zoneId.id,
    arm = arm?.name?.lowercase(),
    position = position?.name?.lowercase(),
    note = note,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
    photo = photo?.fileName,
)

/** Maps back to a [Reading]; throws [IllegalArgumentException] for values a validated backup can't have. */
fun BackupReading.toReading(): Reading = Reading(
    id = id,
    systolic = systolic,
    diastolic = diastolic,
    pulse = pulse,
    measuredAt = Instant.parse(measuredAt),
    zoneId = ZoneId.of(zoneId),
    arm = arm?.let { key -> Arm.entries.first { it.name.lowercase() == key } },
    position = position?.let { key -> Position.entries.first { it.name.lowercase() == key } },
    note = note,
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt),
    photo = photo?.let(::PhotoRef),
)

fun Reminder.toBackupReminder(): BackupReminder = BackupReminder(
    id = id,
    hour = hour,
    minute = minute,
    days = daysOfWeek.sorted().map { it.name.lowercase() },
    enabled = enabled,
)

/** Maps back to a [Reminder]; throws [IllegalArgumentException] for unknown day keys. */
fun BackupReminder.toReminder(): Reminder = Reminder(
    id = id,
    hour = hour,
    minute = minute,
    daysOfWeek = days.mapTo(LinkedHashSet()) { key -> DayOfWeek.entries.first { it.name.lowercase() == key } },
    enabled = enabled,
)
