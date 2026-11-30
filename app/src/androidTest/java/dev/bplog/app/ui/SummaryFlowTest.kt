package dev.bplog.app.ui

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.bplog.app.MainActivity
import dev.bplog.app.ui.robots.SummaryRobot
import dev.bplog.app.ui.robots.TestData
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.temporal.ChronoUnit.HOURS
import kotlin.test.assertTrue

/** Spec user story 3 acceptance scenarios (quickstart.md "US3"). */
@RunWith(AndroidJUnit4::class)
class SummaryFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val data = TestData()
    private val summary by lazy { SummaryRobot(compose) }

    @Before
    fun clearData() {
        data.clear()
        compose.waitForIdle()
    }

    /** Days ago, minus an hour so a reading is never exactly on a period edge. */
    private fun seedDaysAgo(systolic: Int, diastolic: Int, days: Long) =
        data.seed(systolic, diastolic, ago = days * 24 + 1, unit = HOURS)

    @Test
    fun sevenDayAverageMatchesTheSpecExample() {
        seedDaysAgo(120, 80, 1)
        seedDaysAgo(130, 85, 2)
        seedDaysAgo(140, 90, 3)
        seedDaysAgo(180, 110, 20) // outside 7 days

        summary.open().selectPeriod("7 days").waitForText("130/85 mmHg")
            .assertShown("130/85 mmHg").assertShown("Based on 3 readings")
    }

    @Test
    fun thirtyDayPeriodExcludesOlderReadings() {
        for (day in 0L until 60L) seedDaysAgo(120 + (day % 5).toInt(), 80, day)

        summary.open().selectPeriod("30 days").waitForText("Based on 30 readings")
            .selectPeriod("All").waitForText("Based on 60 readings")
    }

    @Test
    fun oneReadingIsNotEnoughForATrend() {
        seedDaysAgo(125, 82, 1)

        summary.open().waitForText("Not enough data for a trend").assertShown("Based on 1 reading")
    }

    @Test
    fun chartHasATextDescriptionAndCategoriesShowTextWithDisclaimer() {
        seedDaysAgo(120, 80, 1)
        seedDaysAgo(165, 104, 2)

        summary.open()
        val description = summary.chartDescription()
        assertTrue("2 readings" in description, description)
        assertTrue("143/92" in description, description)
        summary.assertCategoryShown("Grade 2 hypertension").assertDisclaimerShown()
    }

    @Test
    fun emptyPeriodSaysSo() {
        seedDaysAgo(120, 80, 40)

        summary.open().selectPeriod("7 days").waitForText("No readings in this period")
    }

    /** Feature 002 US4: readings without values are left out, and the summary says so. */
    @Test
    fun readingsWithoutValuesAreLeftOutAndCounted() {
        seedDaysAgo(120, 80, 1)
        seedDaysAgo(140, 90, 2)
        data.seedWithPhoto(ago = 3 * 24 + 1, unit = HOURS)

        summary.open().selectPeriod("7 days").waitForText("130/85 mmHg")
            .assertShown("Based on 2 readings")
            .waitForText("1 reading without values isn’t included")
    }
}
