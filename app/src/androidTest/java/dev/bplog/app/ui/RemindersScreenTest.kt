package dev.bplog.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.bplog.app.ui.reminders.ReminderUi
import dev.bplog.app.ui.reminders.RemindersAction
import dev.bplog.app.ui.reminders.RemindersScreen
import dev.bplog.app.ui.reminders.RemindersState
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.UiText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

/**
 * Permission notices on the stateless screen (FR-018a). Denying a real permission in a test would
 * restart the app process, so the notices are checked with prepared state instead.
 */
@RunWith(AndroidJUnit4::class)
class RemindersScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val oneReminder = listOf(ReminderUi(1, "7:30 AM", UiText.DynamicString("Every day"), enabled = true))

    private fun show(state: RemindersState): MutableList<RemindersAction> {
        val actions = mutableListOf<RemindersAction>()
        compose.setContent { BpLogTheme { RemindersScreen(state = state, onAction = { actions += it }) } }
        return actions
    }

    @Test
    fun deniedNotificationsShowANoticeWithASettingsButton() {
        val actions = show(RemindersState(reminders = oneReminder, notificationsAllowed = false, isLoading = false))

        compose.onNodeWithText("Reminders can’t appear", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Open settings").performClick()
        assertEquals(listOf<RemindersAction>(RemindersAction.OnOpenNotificationSettingsClick), actions)
    }

    @Test
    fun missingExactAlarmPermissionOffersPreciseReminders() {
        val actions = show(RemindersState(reminders = oneReminder, exactAlarmsAllowed = false, isLoading = false))

        compose.onNodeWithText("a few minutes late", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Allow precise reminders").performClick()
        assertEquals(listOf<RemindersAction>(RemindersAction.OnAllowPreciseRemindersClick), actions)
    }

    @Test
    fun preciseRemindersDialogOffersAllowAndNotNow() {
        val actions = show(
            RemindersState(reminders = oneReminder, exactAlarmsAllowed = false, showPreciseRemindersDialog = true, isLoading = false),
        )

        compose.onNodeWithText("Get reminders on time?").assertIsDisplayed()
        compose.onNodeWithText("Not now").performClick()
        compose.onNodeWithText("Allow").performClick()
        assertEquals(
            listOf<RemindersAction>(RemindersAction.OnPreciseRemindersDismiss, RemindersAction.OnPreciseRemindersAllow),
            actions,
        )
    }

    @Test
    fun noNoticesWhenEverythingIsAllowed() {
        show(RemindersState(reminders = oneReminder, isLoading = false))
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasText("Open settings")).fetchSemanticsNodes().size)
    }
}
