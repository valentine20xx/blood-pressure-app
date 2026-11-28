package dev.bplog.app.domain

import dev.bplog.app.domain.model.Reminder
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** data-model.md "Next trigger"; contracts/domain-api.md required cases for `nextTrigger`. */
class ReminderScheduleTest {

    private val berlin = ZoneId.of("Europe/Berlin")
    private val everyDay = DayOfWeek.entries.toSet()
    private val weekdays = setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY)

    // Saturday 2026-11-28, 09:30 in Berlin.
    private val saturdayMorning = Instant.parse("2026-11-28T08:30:00Z")

    private fun reminder(hour: Int, minute: Int, days: Set<DayOfWeek> = everyDay) =
        Reminder(id = 1, hour = hour, minute = minute, daysOfWeek = days, enabled = true)

    private fun next(r: Reminder, now: Instant = saturdayMorning, zone: ZoneId = berlin) =
        ReminderSchedule.nextTrigger(r, now, zone)

    @Test
    fun laterTheSameDay() {
        assertEquals(Instant.parse("2026-11-28T20:00:00Z"), next(reminder(21, 0)))
    }

    @Test
    fun alreadyPassedTodayMovesToTomorrow() {
        assertEquals(Instant.parse("2026-11-29T06:30:00Z"), next(reminder(7, 30)))
    }

    @Test
    fun exactlyNowIsNotStrictlyAfterSoItMovesOn() {
        assertEquals(Instant.parse("2026-11-29T08:30:00Z"), next(reminder(9, 30)))
    }

    @Test
    fun skipsToTheNextAllowedWeekday() {
        // Saturday → Monday for a weekdays-only reminder.
        assertEquals(Instant.parse("2026-11-30T06:30:00Z"), next(reminder(7, 30, weekdays)))
    }

    @Test
    fun onlySunday() {
        assertEquals(Instant.parse("2026-11-29T19:00:00Z"), next(reminder(20, 0, setOf(SUNDAY))))
    }

    @Test
    fun sameWeekdayNextWeekWhenTodaysTimeHasPassed() {
        // Saturday-only reminder at 07:00; it's already 09:30 on Saturday.
        assertEquals(Instant.parse("2026-12-05T06:00:00Z"), next(reminder(7, 0, setOf(DayOfWeek.SATURDAY))))
    }

    @Test
    fun springForwardGapUsesTheFirstValidInstantAfterIt() {
        // 2026-03-29 02:00 → 03:00 in Berlin, so 02:30 doesn't exist. 03:00 CEST = 01:00Z.
        val now = Instant.parse("2026-03-28T12:00:00Z")
        assertEquals(Instant.parse("2026-03-29T01:00:00Z"), next(reminder(2, 30, setOf(SUNDAY)), now))
    }

    @Test
    fun fallBackOverlapUsesTheEarlierInstant() {
        // 2026-10-25 03:00 → 02:00 in Berlin, so 02:30 happens twice. First is 02:30 CEST = 00:30Z.
        val now = Instant.parse("2026-10-24T12:00:00Z")
        assertEquals(Instant.parse("2026-10-25T00:30:00Z"), next(reminder(2, 30, setOf(SUNDAY)), now))
    }

    @Test
    fun followsTheDeviceZoneAfterTravel() {
        // Same 07:30 reminder, now in Tokyo: 07:30 JST on Sunday = 22:30Z on Saturday.
        assertEquals(Instant.parse("2026-11-28T22:30:00Z"), next(reminder(7, 30), zone = ZoneId.of("Asia/Tokyo")))
    }

    @Test
    fun resultIsAlwaysStrictlyAfterNow() {
        for (h in 0..23) {
            val t = next(reminder(h, 15))
            assertTrue(t.isAfter(saturdayMorning), "hour $h gave $t")
        }
    }

    @Test
    fun validateAcceptsBoundaries() {
        assertTrue(ReminderSchedule.validate(0, 0, setOf(MONDAY)).isEmpty())
        assertTrue(ReminderSchedule.validate(23, 59, everyDay).isEmpty())
    }

    @Test
    fun validateRejectsBadTimes() {
        assertEquals(listOf(ReminderError.InvalidTime), ReminderSchedule.validate(24, 0, everyDay))
        assertEquals(listOf(ReminderError.InvalidTime), ReminderSchedule.validate(-1, 0, everyDay))
        assertEquals(listOf(ReminderError.InvalidTime), ReminderSchedule.validate(7, 60, everyDay))
    }

    @Test
    fun validateRequiresAtLeastOneDay() {
        assertEquals(listOf(ReminderError.NoDaysSelected), ReminderSchedule.validate(7, 30, emptySet()))
        assertEquals(
            listOf(ReminderError.InvalidTime, ReminderError.NoDaysSelected),
            ReminderSchedule.validate(25, 0, emptySet()),
        )
    }
}
