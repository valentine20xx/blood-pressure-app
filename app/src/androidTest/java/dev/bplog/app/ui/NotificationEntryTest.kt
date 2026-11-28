package dev.bplog.app.ui

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.bplog.app.BpLogApplication
import dev.bplog.app.MainActivity
import dev.bplog.app.reminders.ReminderNotifications
import dev.bplog.app.ui.robots.EditReadingRobot
import dev.bplog.app.ui.robots.HistoryRobot
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Cold start from a tapped reminder notification (contracts/ui-navigation.md "Reminder entry point"). */
@RunWith(AndroidJUnit4::class)
class NotificationEntryTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Before
    fun clearData() {
        ApplicationProvider.getApplicationContext<BpLogApplication>().container.database.clearAllTables()
    }

    @Test
    fun coldStartFromTheNotificationOpensTheAddFormWithHistoryBehindIt() {
        val context = ApplicationProvider.getApplicationContext<BpLogApplication>()
        ActivityScenario.launch<MainActivity>(ReminderNotifications.openAddReadingIntent(context)).use {
            EditReadingRobot(compose).assertOpen().assertTitle("Add reading")
            Espresso.closeSoftKeyboard()
            Espresso.pressBack()
            HistoryRobot(compose).waitForEmptyState()
        }
    }
}
