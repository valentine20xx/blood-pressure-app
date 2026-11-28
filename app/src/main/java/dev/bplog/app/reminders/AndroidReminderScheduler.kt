package dev.bplog.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import dev.bplog.app.domain.ReminderLocalDataSource
import dev.bplog.app.domain.ReminderSchedule
import dev.bplog.app.domain.ReminderScheduler
import dev.bplog.app.domain.model.Reminder
import dev.bplog.app.domain.util.Result
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * One alarm per enabled reminder, at its next trigger (research R12). Exact alarms are used when
 * the user allows them; otherwise a 5-minute window, which keeps FR-018c's "within 5 minutes"
 * except when the phone is in deep idle.
 */
class AndroidReminderScheduler(
    context: Context,
    private val dataSource: ReminderLocalDataSource,
    private val clock: () -> Instant,
    private val zone: () -> ZoneId,
) : ReminderScheduler {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)

    override suspend fun schedule(reminder: Reminder) {
        if (!reminder.enabled || reminder.daysOfWeek.isEmpty()) {
            cancel(reminder.id)
            return
        }
        val at = ReminderSchedule.nextTrigger(reminder, clock(), zone()).toEpochMilli()
        val intent = alarmIntent(appContext, reminder.id, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW.toMillis(), intent)
        }
    }

    override suspend fun cancel(reminderId: Long) {
        alarmIntent(appContext, reminderId, PendingIntent.FLAG_NO_CREATE)?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    override suspend fun rescheduleAll() {
        val all = dataSource.getAll() as? Result.Success ?: return
        all.data.forEach { schedule(it) }
    }

    override suspend fun cancelAll() {
        val all = dataSource.getAll() as? Result.Success ?: return
        all.data.forEach { cancel(it.id) }
    }

    companion object {
        const val ACTION_REMINDER = "dev.bplog.app.action.REMINDER"
        const val EXTRA_REMINDER_ID = "dev.bplog.app.extra.REMINDER_ID"
        private val WINDOW: Duration = Duration.ofMinutes(5)

        /** The alarm's PendingIntent; request code = reminder id. Null with FLAG_NO_CREATE if none. */
        fun alarmIntent(context: Context, reminderId: Long, flags: Int): PendingIntent? =
            PendingIntent.getBroadcast(
                context,
                reminderId.toInt(),
                Intent(context, ReminderReceiver::class.java)
                    .setAction(ACTION_REMINDER)
                    .putExtra(EXTRA_REMINDER_ID, reminderId),
                flags or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}
