package dev.bplog.app.domain.model

import java.time.Instant
import java.time.ZoneId

import dev.bplog.app.domain.EshClassifier

/**
 * One blood pressure measurement. Field rules: specs/001-bp-reading-log/data-model.md "Reading",
 * changed by specs/002-reading-photo/data-model.md: [systolic] and [diastolic] may be null
 * when the reading has a [photo] of the monitor display. The category is derived, never stored.
 */
data class Reading(
    val id: Long = 0,
    val systolic: Int?,
    val diastolic: Int?,
    val pulse: Int?,
    val measuredAt: Instant,
    val zoneId: ZoneId,
    val arm: Arm?,
    val position: Position?,
    val note: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val photo: PhotoRef? = null,
) {
    /** Both systolic and diastolic are present. */
    val hasValues: Boolean get() = systolic != null && diastolic != null

    /** ESH 2023 category; null unless both values are present (constitution II, FR-013). */
    val category: BpCategory?
        get() = if (systolic != null && diastolic != null) EshClassifier.classify(systolic, diastolic) else null
}

enum class Arm { LEFT, RIGHT }

enum class Position { SITTING, STANDING, LYING }

/** Raw values from the entry form, before validation. Numbers are kept as typed. */
data class ReadingInput(
    val systolic: String,
    val diastolic: String,
    val pulse: String,
    val measuredAt: Instant,
    val note: String,
    /** The form has a photo, so systolic and diastolic are optional (002 data-model.md). */
    val hasPhoto: Boolean = false,
)
