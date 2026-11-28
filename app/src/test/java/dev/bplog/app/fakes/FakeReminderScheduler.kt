package dev.bplog.app.fakes

import dev.bplog.app.domain.ReminderScheduler
import dev.bplog.app.domain.model.Reminder

/** Records what would have been scheduled with the system alarm service. */
class FakeReminderScheduler : ReminderScheduler {
    val scheduled = mutableListOf<Reminder>()
    val cancelled = mutableListOf<Long>()

    override suspend fun schedule(reminder: Reminder) {
        scheduled += reminder
    }

    override suspend fun cancel(reminderId: Long) {
        cancelled += reminderId
    }

    override suspend fun rescheduleAll() = Unit

    override suspend fun cancelAll() = Unit
}
