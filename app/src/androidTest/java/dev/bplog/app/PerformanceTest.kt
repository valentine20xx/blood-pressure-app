package dev.bplog.app

import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.bplog.app.data.photo.FilePhotoStore
import dev.bplog.app.debug.DebugTools
import dev.bplog.app.ui.TestTags
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertTrue

/**
 * SC-004 (and 002 SC-005): with 10,000 readings, 1,000 of them with photos, History and Summary
 * each appear within 1 s of being opened.
 * Measured as switching tabs in a running app (cold app start is not part of "opening").
 */
@RunWith(AndroidJUnit4::class)
class PerformanceTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val container get() = ApplicationProvider.getApplicationContext<BpLogApplication>().container

    @Before
    fun seed() = runBlocking {
        container.database.clearAllTables()
        // Feature 002 SC-005: 1,000 of them with photos, half of those without values.
        DebugTools.seed(container, count = 10_000, spanDays = 5_000, withPhotos = true)
    }

    @After
    fun clear() {
        container.database.clearAllTables()
        FilePhotoStore.photosDir(ApplicationProvider.getApplicationContext()).deleteRecursively()
    }

    private fun measure(block: () -> Unit, done: () -> Boolean): Long {
        val start = SystemClock.elapsedRealtime()
        block()
        compose.waitUntil(10_000, done)
        return SystemClock.elapsedRealtime() - start
    }

    private fun historyShown() = compose.onAllNodesWithTag(TestTags.HISTORY_ROW).fetchSemanticsNodes().isNotEmpty()
    private fun summaryShown() = compose.onAllNodes(hasText("Based on", substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun historyAndSummaryOpenWithinOneSecondWith10000Readings() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(15_000) { historyShown() } // app start, not measured

            val summaryMs = measure({ compose.onNodeWithText("Summary").performClick() }) { summaryShown() }
            val historyMs = measure({ compose.onNodeWithText("History").performClick() }) { historyShown() }

            Log.i("PerformanceTest", "10,000 readings: Summary $summaryMs ms, History $historyMs ms")
            assertTrue(summaryMs < 1_000, "Summary took $summaryMs ms")
            assertTrue(historyMs < 1_000, "History took $historyMs ms")
        }
    }
}
