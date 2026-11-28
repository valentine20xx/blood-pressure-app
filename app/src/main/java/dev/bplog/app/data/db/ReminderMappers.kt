package dev.bplog.app.data.db

import dev.bplog.app.domain.model.Reminder
import java.time.DayOfWeek

/** Weekdays ↔ bit mask: Monday = bit 0 … Sunday = bit 6 (data-model.md Reminder.daysOfWeek). */
fun Set<DayOfWeek>.toDayMask(): Int = fold(0) { mask, day -> mask or (1 shl (day.value - 1)) }

fun Int.toDaysOfWeek(): Set<DayOfWeek> = DayOfWeek.entries.filter { this and (1 shl (it.value - 1)) != 0 }.toSet()

fun ReminderEntity.toReminder(): Reminder =
    Reminder(id = id, hour = hour, minute = minute, daysOfWeek = daysOfWeek.toDaysOfWeek(), enabled = enabled)

fun Reminder.toReminderEntity(): ReminderEntity =
    ReminderEntity(id = id, hour = hour, minute = minute, daysOfWeek = daysOfWeek.toDayMask(), enabled = enabled)
