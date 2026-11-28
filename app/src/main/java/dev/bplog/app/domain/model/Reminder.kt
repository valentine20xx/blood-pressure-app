package dev.bplog.app.domain.model

import java.time.DayOfWeek

/** A repeating prompt to measure. Field rules: data-model.md "Reminder". */
data class Reminder(
    val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val daysOfWeek: Set<DayOfWeek>,
    val enabled: Boolean,
)
