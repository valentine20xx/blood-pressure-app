package dev.bplog.app.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import dev.bplog.app.BpLogApplication
import dev.bplog.app.MainActivity
import dev.bplog.app.reminders.ReminderNotifications
import dev.bplog.app.ui.robots.EditReadingRobot
import dev.bplog.app.ui.robots.HistoryRobot
import dev.bplog.app.ui.robots.RemindersRobot
import dev.bplog.app.ui.robots.TestData
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Spec user story 5 acceptance scenarios (quickstart.md "US5"). */
@RunWith(AndroidJUnit4::class)
class RemindersFlowTest {

    // Granted up front so the system permission dialog doesn't cover the app during tests.
    @get:Rule(order = 0)
    val notifications: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else GrantPermissionRule.grant()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val data = TestData()
    private val container get() = ApplicationProvider.getApplicationContext<BpLogApplication>().container
    private val reminders by lazy { RemindersRobot(compose) }

    private fun stored() = runBlocking { container.reminderDataSource.observeAll().first() }

    @Before
    fun clearData() {
        data.clear()
        compose.waitForIdle()
    }

    @After
    fun cancelAlarms() = runBlocking { container.reminderScheduler.cancelAll() }

    @Test
    fun addEditToggleAndDeleteAReminder() {
        reminders.open().tapAdd().saveEditor().waitForText("Every day")
        val added = stored().single()
        assertEquals(8, added.hour)
        assertTrue(added.enabled)

        reminders.openFirstReminder().toggleDay("Sun").saveEditor().waitForText("Mon")
        assertEquals(DayOfWeek.entries.toSet() - DayOfWeek.SUNDAY, stored().single().daysOfWeek)

        reminders.toggleFirstSwitch()
        compose.waitUntil(5_000) { !stored().single().enabled }

        reminders.deleteFirstAndConfirm().waitForEmptyState()
        assertTrue(stored().isEmpty())
    }

    @Test
    fun notificationTapOpensTheAddFormAndBackReturnsToHistory() {
        // The notification's intent, delivered to the running app (onNewIntent). The test keeps
        // it in the test's own task; NotificationEntryTest covers a cold start.
        compose.activityRule.scenario.onActivity { activity ->
            activity.startActivity(ReminderNotifications.openAddReadingIntent(activity).apply { removeFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        }

        EditReadingRobot(compose).assertOpen().assertTitle("Add reading")
        Espresso.closeSoftKeyboard()
        Espresso.pressBack()
        HistoryRobot(compose).waitForEmptyState()
    }

    @Test
    fun openAddReadingExtraIsHandledOnlyOnce() {
        compose.activityRule.scenario.onActivity {
            it.startActivity(ReminderNotifications.openAddReadingIntent(it).apply { removeFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        }
        EditReadingRobot(compose).assertOpen()
        Espresso.closeSoftKeyboard()
        Espresso.pressBack()
        HistoryRobot(compose).waitForEmptyState()

        compose.activityRule.scenario.recreate()

        // The intent that started the activity is still there after recreation; it must not
        // open the form a second time.
        HistoryRobot(compose).waitForEmptyState()
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithTag(TestTags.FIELD_SYSTOLIC).fetchSemanticsNodes().isEmpty())
    }

}
