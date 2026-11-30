package dev.bplog.app.data.db

import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.model.Reading
import java.time.Instant
import java.time.ZoneId

/** Room entity ↔ domain model. Enums are stored by name. */
fun ReadingEntity.toReading(): Reading = Reading(
    id = id,
    systolic = systolic,
    diastolic = diastolic,
    pulse = pulse,
    measuredAt = Instant.ofEpochMilli(measuredAt),
    zoneId = ZoneId.of(zoneId),
    arm = arm?.let(Arm::valueOf),
    position = position?.let(Position::valueOf),
    note = note,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    // A malformed stored name is treated as no photo rather than resolved to a path.
    photo = PhotoRef.parse(photoFileName),
)

fun Reading.toReadingEntity(): ReadingEntity = ReadingEntity(
    id = id,
    systolic = systolic,
    diastolic = diastolic,
    pulse = pulse,
    measuredAt = measuredAt.toEpochMilli(),
    zoneId = zoneId.id,
    arm = arm?.name,
    position = position?.name,
    note = note,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    photoFileName = photo?.fileName,
)
