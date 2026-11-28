package dev.bplog.app.domain

import dev.bplog.app.domain.model.Reminder
import dev.bplog.app.domain.util.Error
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

sealed interface ReminderError : Error {
    data object InvalidTime : ReminderError
    data object NoDaysSelected : ReminderError
}

/** When reminders fire (data-model.md "Reminder", "Next trigger"). */
object ReminderSchedule {

    fun validate(hour: Int, minute: Int, daysOfWeek: Set<DayOfWeek>): List<ReminderError> = buildList {
        if (hour !in 0..23 || minute !in 0..59) add(ReminderError.InvalidTime)
        if (daysOfWeek.isEmpty()) add(ReminderError.NoDaysSelected)
    }

    /**
     * The earliest moment strictly after [now] that falls on one of the reminder's weekdays at
     * its time of day, in [zone] (the device's current zone, so reminders follow travel).
     * If the local time doesn't exist (clocks jump forward), the first valid moment after the
     * gap is used; if it happens twice (clocks go back), the earlier one is used.
     */
    fun nextTrigger(reminder: Reminder, now: Instant, zone: ZoneId): Instant {
        require(reminder.daysOfWeek.isNotEmpty()) { "Reminder ${reminder.id} has no days" }
        val today = now.atZone(zone).toLocalDate()
        val time = LocalTime.of(reminder.hour, reminder.minute)
        // 8 days covers "same weekday next week" when today's time has already passed.
        for (offset in 0L..7L) {
            val date = today.plusDays(offset)
            if (date.dayOfWeek !in reminder.daysOfWeek) continue
            val candidate = resolve(LocalDateTime.of(date, time), zone)
            if (candidate.isAfter(now)) return candidate
        }
        error("No trigger found for reminder ${reminder.id}")
    }

    private fun resolve(local: LocalDateTime, zone: ZoneId): Instant {
        val rules = zone.rules
        if (rules.getValidOffsets(local).isEmpty()) {
            // In a spring-forward gap: the transition instant is the first valid moment after it.
            return rules.getTransition(local).instant
        }
        // ZonedDateTime.of picks the earlier offset during a fall-back overlap.
        return ZonedDateTime.of(local, zone).toInstant()
    }
}
