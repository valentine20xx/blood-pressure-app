package dev.bplog.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.bplog.app.BpLogApplication
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** A reminder's alarm fired: show the notification, then set the alarm for the next time. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(AndroidReminderScheduler.EXTRA_REMINDER_ID, -1)
        if (id < 0) return
        val container = (context.applicationContext as BpLogApplication).container
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val reminder = (container.reminderDataSource.get(id) as? Result.Success)?.data ?: return@launch
                val today = container.clock().atZone(container.zone()).dayOfWeek
                // Checked again because the reminder may have changed since the alarm was set.
                if (reminder.enabled && today in reminder.daysOfWeek) {
                    ReminderNotifications.show(context, reminder.id)
                }
                container.reminderScheduler.schedule(reminder)
            } finally {
                pending.finish()
            }
        }
    }
}
