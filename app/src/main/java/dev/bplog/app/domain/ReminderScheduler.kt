package dev.bplog.app.domain

import dev.bplog.app.domain.model.Reminder

/** Keeps system alarms in step with stored reminders (research R12). */
interface ReminderScheduler {
    /** Sets the alarm for the reminder's next trigger, or cancels it if the reminder is off. */
    suspend fun schedule(reminder: Reminder)

    suspend fun cancel(reminderId: Long)

    /** Re-creates alarms for every enabled reminder (after boot, app update, time changes). */
    suspend fun rescheduleAll()

    /** Cancels the alarms of every stored reminder. */
    suspend fun cancelAll()
}
