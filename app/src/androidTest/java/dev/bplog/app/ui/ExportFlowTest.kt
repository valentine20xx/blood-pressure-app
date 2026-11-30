package dev.bplog.app.ui

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.espresso.intent.matcher.IntentMatchers.hasType
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.MainActivity
import dev.bplog.app.ui.robots.ExportRobot
import dev.bplog.app.ui.robots.TestData
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.`is`
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit.HOURS
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Spec user story 4 acceptance scenarios (quickstart.md "US4"). */
@RunWith(AndroidJUnit4::class)
class ExportFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val data = TestData()
    private val export by lazy { ExportRobot(compose) }
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val savedFile = File(context.cacheDir, "export-flow-test.csv")
    private val expectedName = LocalDate.now().let { "bp-log_${it.minusDays(30)}_$it.csv" }

    @Before
    fun setUp() {
        data.clear()
        savedFile.delete()
        compose.waitForIdle()
        Intents.init()
        // Stand in for the system file picker and share sheet, so nothing leaves the test.
        intending(hasAction(Intent.ACTION_CREATE_DOCUMENT))
            .respondWith(ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(savedFile))))
        intending(hasAction(Intent.ACTION_CHOOSER)).respondWith(ActivityResult(Activity.RESULT_OK, null))
    }

    @After
    fun tearDown() {
        Intents.release()
        savedFile.delete()
    }

    @Test
    fun saveToDeviceWritesEveryReadingInTheRange() {
        data.seed(128, 82, ago = 24, unit = HOURS)
        data.seed(142, 88, ago = 24 * 5, unit = HOURS)
        data.seed(150, 95, ago = 24 * 45, unit = HOURS) // outside the default 30 days

        export.openFromHistoryMenu().waitForText("2 readings").tapSave().waitForText("Export saved")

        intended(allOf(hasAction(Intent.ACTION_CREATE_DOCUMENT), hasExtra(Intent.EXTRA_TITLE, expectedName)))
        val lines = savedFile.readText(Charsets.UTF_8).removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertEquals(3, lines.size, lines.joinToString("\n"))
        assertTrue(lines[0].startsWith("measured_at,time_zone,systolic_mmhg"))
        assertTrue(lines[1].contains(",142,88,"))
        assertTrue(lines[2].contains(",128,82,"))
    }

    /** Feature 002, CSV contract v3: photo readings get a row with empty values and has_photo. */
    @Test
    fun photoReadingsAreExportedWithEmptyValuesAndHasPhoto() {
        data.seed(128, 82, ago = 24 * 2, unit = HOURS)
        data.seedWithPhoto(ago = 24, unit = HOURS)

        export.openFromHistoryMenu().waitForText("2 readings").tapSave().waitForText("Export saved")

        val text = savedFile.readText(Charsets.UTF_8)
        val lines = text.removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertEquals(
            "measured_at,time_zone,systolic_mmhg,diastolic_mmhg,pulse_bpm,arm,position,category,note,has_photo",
            lines[0],
        )
        assertTrue(lines[1].endsWith(",128,82,,,,normal,,no"), lines[1])
        assertTrue(lines[2].endsWith(",,,,,,,,yes"), lines[2])
        assertTrue(!text.contains(".jpg"), "photos and file names are never exported")
    }

    @Test
    fun shareOpensTheSystemChooserWithACsvFile() {
        data.seed(128, 82, ago = 24, unit = HOURS)

        export.openFromHistoryMenu().waitForText("1 reading").tapShare()

        compose.waitForIdle()
        intended(
            allOf(
                hasAction(Intent.ACTION_CHOOSER),
                hasExtra(`is`(Intent.EXTRA_INTENT), allOf(hasAction(Intent.ACTION_SEND), hasType("text/csv"))),
            ),
        )
    }

    @Test
    fun emptyRangeSaysNothingToExport() {
        data.seed(150, 95, ago = 24 * 45, unit = HOURS)

        export.openFromHistoryMenu().tapShare().waitForText("Nothing to export")
        assertTrue(Intents.getIntents().none { it.action == Intent.ACTION_CHOOSER })
        assertTrue(!File(context.cacheDir, "exports/$expectedName").exists())
    }
}
