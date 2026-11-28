package dev.bplog.app.ui.reminders

import dev.bplog.app.R
import dev.bplog.app.domain.ReminderError
import dev.bplog.app.domain.model.Reminder
import dev.bplog.app.fakes.FakeReminderLocalDataSource
import dev.bplog.app.fakes.FakeReminderScheduler
import dev.bplog.app.fakes.MainDispatcherRule
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** User story 5 (spec FR-018 to FR-018c). */
@OptIn(ExperimentalCoroutinesApi::class)
class RemindersViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val dataSource = FakeReminderLocalDataSource()
    private val scheduler = FakeReminderScheduler()
    private val vm by lazy { RemindersViewModel(dataSource, scheduler) }

    private suspend fun current(): RemindersState = vm.state.first { !it.isLoading }

    /** Collects every event the ViewModel sends during the test. */
    private fun TestScope.collectEvents(): List<RemindersEvent> {
        val events = mutableListOf<RemindersEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    private fun addReminder(hour: Int, minute: Int, days: Set<DayOfWeek>? = null) {
        vm.onAction(RemindersAction.OnAddClick)
        vm.onAction(RemindersAction.OnEditorTimePicked(hour, minute))
        if (days != null) {
            // Start from "every day" and switch off the days not wanted.
            DayOfWeek.entries.filter { it !in days }.forEach { vm.onAction(RemindersAction.OnEditorDayToggle(it)) }
        }
        vm.onAction(RemindersAction.OnEditorSave)
    }

    @Test
    fun startsEmpty() = runTest {
        assertTrue(current().reminders.isEmpty())
        assertTrue(current().isEmpty)
    }

    @Test
    fun newReminderDefaultsTo8amEveryDay() = runTest {
        vm.onAction(RemindersAction.OnAddClick)
        val editor = assertNotNull(current().editor)
        assertNull(editor.id)
        assertEquals(8, editor.hour)
        assertEquals(0, editor.minute)
        assertEquals(DayOfWeek.entries.toSet(), editor.days)
    }

    @Test
    fun savingCreatesAnEnabledReminderAndSchedulesIt() = runTest {
        addReminder(7, 30)

        val saved = dataSource.all.single()
        assertEquals(Reminder(id = saved.id, hour = 7, minute = 30, daysOfWeek = DayOfWeek.entries.toSet(), enabled = true), saved)
        assertEquals(listOf(saved), scheduler.scheduled)
        assertNull(current().editor)
        assertEquals(1, current().reminders.size)
    }

    @Test
    fun onlyTheFirstReminderAsksForNotificationPermission() = runTest {
        val events = collectEvents()
        addReminder(7, 30)
        addReminder(21, 0)

        assertEquals(1, events.count { it == RemindersEvent.RequestNotificationPermission })
    }

    @Test
    fun noPermissionRequestWithoutCreatingAReminder() = runTest {
        val events = collectEvents()
        vm.onAction(RemindersAction.OnAddClick)
        vm.onAction(RemindersAction.OnEditorDismiss)
        assertTrue(events.isEmpty())
        assertNull(current().editor)
    }

    @Test
    fun weekdaysCanBeChosen() = runTest {
        addReminder(21, 0, setOf(MONDAY, SATURDAY))
        assertEquals(setOf(MONDAY, SATURDAY), dataSource.all.single().daysOfWeek)
    }

    @Test
    fun noDaysSelectedIsRejected() = runTest {
        vm.onAction(RemindersAction.OnAddClick)
        DayOfWeek.entries.forEach { vm.onAction(RemindersAction.OnEditorDayToggle(it)) }
        vm.onAction(RemindersAction.OnEditorSave)

        assertEquals(listOf(ReminderError.NoDaysSelected), current().editor?.errors)
        assertTrue(dataSource.all.isEmpty())
        assertTrue(scheduler.scheduled.isEmpty())
    }

    @Test
    fun duplicateShowsAWarningButSaves() = runTest {
        val events = collectEvents()
        addReminder(7, 30)
        addReminder(7, 30)

        assertEquals(2, dataSource.all.size)
        assertTrue(events.contains(RemindersEvent.ShowMessage(UiText.StringResource(R.string.reminder_duplicate))))
    }

    @Test
    fun togglingOffCancelsAndOnSchedulesAgain() = runTest {
        addReminder(7, 30)
        val id = dataSource.all.single().id

        vm.onAction(RemindersAction.OnToggle(id, enabled = false))
        assertFalse(dataSource.all.single().enabled)
        assertEquals(listOf(id), scheduler.cancelled)
        assertFalse(current().reminders.single().enabled, "a disabled reminder stays in the list")

        vm.onAction(RemindersAction.OnToggle(id, enabled = true))
        assertTrue(dataSource.all.single().enabled)
        assertEquals(2, scheduler.scheduled.size)
    }

    @Test
    fun editingChangesTimeAndReschedules() = runTest {
        addReminder(7, 30)
        val id = dataSource.all.single().id

        vm.onAction(RemindersAction.OnReminderClick(id))
        val editor = assertNotNull(current().editor)
        assertEquals(id, editor.id)
        vm.onAction(RemindersAction.OnEditorTimePicked(6, 45))
        vm.onAction(RemindersAction.OnEditorDayToggle(SUNDAY))
        vm.onAction(RemindersAction.OnEditorSave)

        val updated = dataSource.all.single()
        assertEquals(6, updated.hour)
        assertEquals(45, updated.minute)
        assertFalse(SUNDAY in updated.daysOfWeek)
        assertEquals(updated, scheduler.scheduled.last())
    }

    @Test
    fun deleteNeedsConfirmationAndCancelsTheAlarm() = runTest {
        addReminder(7, 30)
        val id = dataSource.all.single().id

        vm.onAction(RemindersAction.OnDeleteClick(id))
        assertEquals(id, current().confirmDeleteId)
        vm.onAction(RemindersAction.OnDeleteDismiss)
        assertEquals(1, dataSource.all.size)

        vm.onAction(RemindersAction.OnDeleteClick(id))
        vm.onAction(RemindersAction.OnDeleteConfirm)
        assertTrue(dataSource.all.isEmpty())
        assertEquals(listOf(id), scheduler.cancelled)
    }

    @Test
    fun noticesFollowPermissionStateAndOnlyShowWithReminders() = runTest {
        vm.onAction(RemindersAction.OnPermissionsChecked(notificationsAllowed = false, exactAlarmsAllowed = false))
        assertFalse(current().showNotificationsOffNotice, "no notice before any reminder exists")

        addReminder(7, 30)
        vm.onAction(RemindersAction.OnNotificationPermissionAnswered)
        assertTrue(current().showNotificationsOffNotice)
        assertFalse(current().showExactAlarmNotice, "the timing notice only matters once notifications can appear")

        vm.onAction(RemindersAction.OnPermissionsChecked(notificationsAllowed = true, exactAlarmsAllowed = false))
        assertFalse(current().showNotificationsOffNotice)
        assertTrue(current().showExactAlarmNotice)

        vm.onAction(RemindersAction.OnPermissionsChecked(notificationsAllowed = true, exactAlarmsAllowed = true))
        assertFalse(current().showExactAlarmNotice)
    }

    // --- Asking for precise reminders with the first reminder (FR-018c) ---

    /** The Root composable reports permission state, then that the notification prompt was answered. */
    private fun answerNotificationPrompt(notificationsAllowed: Boolean, exactAlarmsAllowed: Boolean) {
        vm.onAction(RemindersAction.OnPermissionsChecked(notificationsAllowed, exactAlarmsAllowed))
        vm.onAction(RemindersAction.OnNotificationPermissionAnswered)
    }

    @Test
    fun firstReminderOffersPreciseRemindersAfterTheNotificationPrompt() = runTest {
        vm.onAction(RemindersAction.OnPermissionsChecked(notificationsAllowed = false, exactAlarmsAllowed = false))
        addReminder(21, 45)
        assertFalse(current().showPreciseRemindersDialog, "not stacked on top of the system prompt")

        answerNotificationPrompt(notificationsAllowed = true, exactAlarmsAllowed = false)
        assertTrue(current().showPreciseRemindersDialog)

        vm.onAction(RemindersAction.OnPreciseRemindersAllow)
        assertFalse(current().showPreciseRemindersDialog)
    }

    @Test
    fun notNowClosesTheDialogAndLeavesTheNotice() = runTest {
        addReminder(21, 45)
        answerNotificationPrompt(notificationsAllowed = true, exactAlarmsAllowed = false)

        vm.onAction(RemindersAction.OnPreciseRemindersDismiss)
        assertFalse(current().showPreciseRemindersDialog)
        assertTrue(current().showExactAlarmNotice)
    }

    @Test
    fun noPreciseDialogWhenAlreadyAllowed() = runTest {
        addReminder(21, 45)
        answerNotificationPrompt(notificationsAllowed = true, exactAlarmsAllowed = true)
        assertFalse(current().showPreciseRemindersDialog)
    }

    @Test
    fun noPreciseDialogWhenNotificationsWereDenied() = runTest {
        addReminder(21, 45)
        answerNotificationPrompt(notificationsAllowed = false, exactAlarmsAllowed = false)
        assertFalse(current().showPreciseRemindersDialog, "pointless while reminders can't appear at all")
        assertTrue(current().showNotificationsOffNotice)
    }

    @Test
    fun onlyTheFirstReminderOffersPreciseReminders() = runTest {
        addReminder(7, 30)
        answerNotificationPrompt(notificationsAllowed = true, exactAlarmsAllowed = false)
        vm.onAction(RemindersAction.OnPreciseRemindersDismiss)

        addReminder(21, 0)
        vm.onAction(RemindersAction.OnNotificationPermissionAnswered)
        assertFalse(current().showPreciseRemindersDialog)
    }

    @Test
    fun notificationsOffNoticeWaitsUntilThePromptIsAnswered() = runTest {
        vm.onAction(RemindersAction.OnPermissionsChecked(notificationsAllowed = false, exactAlarmsAllowed = true))
        addReminder(7, 30)
        assertFalse(current().showNotificationsOffNotice, "hidden while the system prompt is open")

        answerNotificationPrompt(notificationsAllowed = false, exactAlarmsAllowed = true)
        assertTrue(current().showNotificationsOffNotice)
    }

    @Test
    fun timePickerOpensAndCloses() = runTest {
        vm.onAction(RemindersAction.OnAddClick)
        vm.onAction(RemindersAction.OnEditorTimeClick)
        assertTrue(current().showTimePicker)
        vm.onAction(RemindersAction.OnEditorTimePicked(9, 15))
        assertFalse(current().showTimePicker)
        assertEquals(9, current().editor?.hour)
    }
}
