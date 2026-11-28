package dev.bplog.app.domain.model

import java.time.Instant
import java.time.ZoneId

/**
 * One blood pressure measurement. Field rules: specs/001-bp-reading-log/data-model.md "Reading".
 * The category is derived from [systolic] and [diastolic] and never stored.
 */
data class Reading(
    val id: Long = 0,
    val systolic: Int,
    val diastolic: Int,
    val pulse: Int?,
    val measuredAt: Instant,
    val zoneId: ZoneId,
    val arm: Arm?,
    val position: Position?,
    val note: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
)

enum class Arm { LEFT, RIGHT }

enum class Position { SITTING, STANDING, LYING }

/** Raw values from the entry form, before validation. Numbers are kept as typed. */
data class ReadingInput(
    val systolic: String,
    val diastolic: String,
    val pulse: String,
    val measuredAt: Instant,
    val note: String,
)
