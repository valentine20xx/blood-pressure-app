package dev.bplog.app.ui

import android.os.SystemClock
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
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
import kotlin.test.assertTrue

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

    // Feature 005 (spec US3): the splash on the reminder path.

    private fun overlayShown() = compose.onAllNodesWithTag(TestTags.SPLASH_OVERLAY).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun coldStartFromTheNotificationShowsTheSplashThenTheForm() {
        val context = ApplicationProvider.getApplicationContext<BpLogApplication>()
        MainActivity.splashOverlayEnabled = true
        try {
            val launched = SystemClock.uptimeMillis()
            ActivityScenario.launch<MainActivity>(ReminderNotifications.openAddReadingIntent(context)).use {
                assertTrue(overlayShown(), "No splash on a cold start from the notification")
                compose.waitUntil(timeoutMillis = 3_000) { !overlayShown() }
                val gone = SystemClock.uptimeMillis() - launched
                assertTrue(gone <= 2_500, "Splash shown for $gone ms")
                // Straight to the form, no extra tap (SC-005).
                EditReadingRobot(compose).assertOpen().assertTitle("Add reading")
            }
        } finally {
            MainActivity.splashOverlayEnabled = false
        }
    }

    @Test
    fun notificationWhileTheAppIsOpenOpensTheFormWithoutTheSplash() {
        val context = ApplicationProvider.getApplicationContext<BpLogApplication>()
        MainActivity.splashOverlayEnabled = true
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.waitUntil(timeoutMillis = 3_000) { !overlayShown() }
                HistoryRobot(compose).waitForEmptyState()

                // Delivered to the running activity through onNewIntent.
                context.startActivity(ReminderNotifications.openAddReadingIntent(context))
                val until = SystemClock.uptimeMillis() + 1_500
                while (SystemClock.uptimeMillis() < until) {
                    assertTrue(!overlayShown(), "The splash showed for a notification while the app was open")
                    Thread.sleep(50)
                }
                EditReadingRobot(compose).assertOpen().assertTitle("Add reading")
            }
        } finally {
            MainActivity.splashOverlayEnabled = false
        }
    }
}
