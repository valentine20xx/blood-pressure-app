package dev.bplog.app.reminders

import android.app.PendingIntent
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.data.RoomReminderDataSource
import dev.bplog.app.data.db.BpDatabase
import dev.bplog.app.domain.model.Reminder
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** research R12: one alarm per enabled reminder, keyed by its id. */
@RunWith(AndroidJUnit4::class)
class ReminderSchedulerTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = Room.inMemoryDatabaseBuilder(context, BpDatabase::class.java).build()
    private val dataSource = RoomReminderDataSource(db.reminderDao())
    private val scheduler = AndroidReminderScheduler(context, dataSource, { Instant.now() }, { ZoneId.systemDefault() })
    private val usedIds = mutableListOf<Long>()

    private fun alarmExists(id: Long) =
        AndroidReminderScheduler.alarmIntent(context, id, PendingIntent.FLAG_NO_CREATE) != null

    private suspend fun add(enabled: Boolean): Reminder {
        val r = Reminder(hour = 7, minute = 30, daysOfWeek = DayOfWeek.entries.toSet(), enabled = enabled)
        val id = (dataSource.add(r) as Result.Success).data
        usedIds += id
        return r.copy(id = id)
    }

    @After
    fun tearDown() = runTest {
        usedIds.forEach { scheduler.cancel(it) }
        db.close()
    }

    @Test
    fun scheduleCreatesAnAlarmAndCancelRemovesIt() = runTest {
        val r = add(enabled = true)

        scheduler.schedule(r)
        assertTrue(alarmExists(r.id))

        scheduler.cancel(r.id)
        assertFalse(alarmExists(r.id))
    }

    @Test
    fun schedulingADisabledReminderCancelsItsAlarm() = runTest {
        val r = add(enabled = true)
        scheduler.schedule(r)

        scheduler.schedule(r.copy(enabled = false))
        assertFalse(alarmExists(r.id))
    }

    @Test
    fun rescheduleAllRestoresEveryEnabledReminder() = runTest {
        val on1 = add(enabled = true)
        val on2 = add(enabled = true)
        val off = add(enabled = false)

        scheduler.rescheduleAll()

        assertTrue(alarmExists(on1.id))
        assertTrue(alarmExists(on2.id))
        assertFalse(alarmExists(off.id))
    }

    @Test
    fun cancelAllRemovesEveryAlarm() = runTest {
        val a = add(enabled = true)
        val b = add(enabled = true)
        scheduler.rescheduleAll()

        scheduler.cancelAll()

        assertFalse(alarmExists(a.id))
        assertFalse(alarmExists(b.id))
    }
}
