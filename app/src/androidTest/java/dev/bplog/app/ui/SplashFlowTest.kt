package dev.bplog.app.ui

import android.os.SystemClock
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.bplog.app.MainActivity
import dev.bplog.app.ui.robots.TestData
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.temporal.ChronoUnit.HOURS
import kotlin.test.assertTrue

/**
 * Starting the app with the splash (spec US1, contracts/splash-ui.md "When the splash appears"
 * and "Timing"). The overlay is on for these tests only (see `BpLogTestRunner`).
 */
@RunWith(AndroidJUnit4::class)
class SplashFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val data = TestData()

    @Before
    fun setUp() {
        data.clear()
        MainActivity.splashOverlayEnabled = true
    }

    @After
    fun tearDown() {
        MainActivity.splashOverlayEnabled = false
    }

    private fun overlayShown() = compose.onAllNodesWithTag(TestTags.SPLASH_OVERLAY).fetchSemanticsNodes().isNotEmpty()

    private fun shown(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun splashEndsWithinTwoSecondsAndHistoryAlreadyShowsTheReadings() {
        data.seed(128, 82, ago = 1, unit = HOURS)
        data.seed(131, 84, ago = 2, unit = HOURS)

        val launched = SystemClock.uptimeMillis()
        ActivityScenario.launch(MainActivity::class.java).use {
            assertTrue(overlayShown(), "The splash overlay is not shown at start")
            // TalkBack cannot reach History behind the splash (contracts/splash-ui.md "Accessibility" 1).
            assertTrue(compose.onAllNodesWithTag(TestTags.ADD_READING).fetchSemanticsNodes().isEmpty(), "History is reachable behind the splash")

            // The overlay covers the screen while History loads underneath; it ends on time.
            compose.waitUntil(timeoutMillis = 3_000) { !overlayShown() }
            val gone = SystemClock.uptimeMillis() - launched
            assertTrue(gone <= 2_500, "Splash shown for $gone ms")
            assertTrue(gone >= 700, "Splash ended after only $gone ms; the minimum is 1 s from creation")

            // The first frame without the splash already has the readings, not the empty state.
            assertTrue(shown("128/82"), "History did not show the readings when the splash ended")
            assertTrue(!shown("No readings yet"), "History showed the empty state")
            assertTrue(compose.onAllNodesWithTag(TestTags.ADD_READING).fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Test
    fun emptyHistoryStillEndsTheSplash() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(timeoutMillis = 3_000) { !overlayShown() }
            assertTrue(shown("No readings yet"))
        }
    }

    @Test
    fun rotationDuringTheSplashDoesNotRestartIt() {
        data.seed(128, 82, ago = 1, unit = HOURS)
        val launched = SystemClock.uptimeMillis()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            Thread.sleep(400)
            scenario.recreate()
            assertTrue(overlayShown(), "The splash vanished on recreation")
            compose.waitUntil(timeoutMillis = 3_000) { !overlayShown() }
            val gone = SystemClock.uptimeMillis() - launched
            assertTrue(gone <= 2_500, "Splash restarted on recreation: shown for $gone ms")

            // Once it is gone it stays gone, also after another recreation.
            scenario.recreate()
            compose.waitForIdle()
            assertTrue(!overlayShown(), "The splash came back after a configuration change")
            assertTrue(shown("128/82"))
        }
    }
}
