package dev.bplog.app.ui

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.espresso.intent.matcher.IntentMatchers.hasType
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.MainActivity
import dev.bplog.app.ui.robots.TestData
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit.DAYS
import java.time.temporal.ChronoUnit.HOURS
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

/**
 * specs/004-pdf-report user story 1 through the app (quickstart.md "US1"). The system "save as"
 * screen and share sheet are answered by espresso-intents, so nothing leaves the test.
 */
@RunWith(AndroidJUnit4::class)
class ReportFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val data = TestData()
    private val saved = File(context.cacheDir, "report-flow-test.pdf")

    @Before
    fun setUp() {
        data.clear()
        saved.delete()
        Intents.init()
        intending(hasAction(Intent.ACTION_CREATE_DOCUMENT))
            .respondWith(ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(saved))))
        intending(hasAction(Intent.ACTION_CHOOSER)).respondWith(ActivityResult(Activity.RESULT_OK, null))
        compose.waitForIdle()
    }

    @After
    fun tearDown() {
        Intents.release()
        saved.delete()
    }

    private fun waitForText(text: String, timeoutMs: Long = 20_000) = compose.waitUntil(timeoutMs) {
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openReportScreen() {
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("PDF report").performClick()
        waitForText("Save to device")
    }

    private fun expectedName(): String {
        val oldest = data.stored().minOf { it.measuredAt.atZone(it.zoneId).toLocalDate() }
        return "bp-log-report_${oldest}_${LocalDate.now(ZoneId.systemDefault())}.pdf"
    }

    @Test
    fun reportIsSavedWhereTheUserChose() {
        data.seed(128, 82, ago = 40, unit = DAYS)
        data.seedWithPhoto(ago = 1, unit = HOURS)
        openReportScreen()
        waitForText("2 readings in this range", 5_000)

        compose.onNodeWithTag(TestTags.REPORT_SAVE).performScrollTo().performClick()

        waitForText("Report saved")
        intended(allOf(hasAction(Intent.ACTION_CREATE_DOCUMENT), hasType("application/pdf"), hasExtra(Intent.EXTRA_TITLE, expectedName())))
        assertContentEquals("%PDF".toByteArray(), saved.readBytes().copyOf(4))
    }

    @Test
    fun shareOpensTheChooserWithOnePdf() {
        data.seed(128, 82, ago = 2, unit = HOURS)
        openReportScreen()

        compose.onNodeWithTag(TestTags.REPORT_SHARE).performScrollTo().performClick()

        compose.waitUntil(20_000) { File(File(context.cacheDir, "report"), expectedName()).exists() }
        compose.waitForIdle()
        intended(hasAction(Intent.ACTION_CHOOSER))
        assertTrue(File(File(context.cacheDir, "report"), expectedName()).length() > 0)
    }

    @Test
    fun withoutReadingsThereIsNothingToReport() {
        openReportScreen()
        waitForText("Nothing to report in this date range.", 5_000)
        compose.onNodeWithTag(TestTags.REPORT_SAVE).assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.REPORT_SHARE).assertIsNotEnabled()
    }
}
