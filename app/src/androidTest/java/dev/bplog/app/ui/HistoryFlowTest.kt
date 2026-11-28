package dev.bplog.app.ui

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.bplog.app.MainActivity
import dev.bplog.app.ui.robots.AboutRobot
import dev.bplog.app.ui.robots.EditReadingRobot
import dev.bplog.app.ui.robots.HistoryRobot
import dev.bplog.app.ui.robots.TestData
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneId
import java.time.temporal.ChronoUnit.HOURS
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Spec user story 2 acceptance scenarios (quickstart.md "US2"). */
@RunWith(AndroidJUnit4::class)
class HistoryFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val data = TestData()
    private val history by lazy { HistoryRobot(compose) }
    private val form by lazy { EditReadingRobot(compose) }
    private val about by lazy { AboutRobot(compose) }

    @Before
    fun clearData() {
        data.clear()
        compose.waitForIdle()
    }

    @Test
    fun listsAllReadingsNewestFirstWithCategory() {
        for (i in 1..20) data.seed(systolic = 100 + i, diastolic = 70, ago = i.toLong(), unit = HOURS)

        history.waitForReading("101/70").assertFirstRowShows("101/70").assertCategoryShown("Optimal")
        assertEquals(20, data.stored().size)
    }

    @Test
    fun editingKeepsTheMeasurementTime() {
        val id = data.seed(130, 85, ago = 3, unit = HOURS)
        val before = data.stored().single()

        history.waitForReading("130/85").openReading("130/85")
        form.assertTitle("Edit reading").replaceDiastolic("78").save()
        history.waitForReading("130/78")

        val after = data.stored().single()
        assertEquals(id, after.id)
        assertEquals(78, after.diastolic)
        assertEquals(before.measuredAt, after.measuredAt)
        assertEquals(before.createdAt, after.createdAt)
    }

    @Test
    fun deleteAsksForConfirmationAndUndoRestores() {
        data.seed(125, 82, ago = 1, unit = HOURS)
        val original = data.stored().single()

        history.waitForReading("125/82").tapDeleteOnFirstRow().assertDeleteDialogShown().confirmDelete().waitForDeletedMessage()
        assertTrue(data.stored().isEmpty())

        history.tapUndo().waitForReading("125/82")
        assertEquals(listOf(original), data.stored())
    }

    @Test
    fun cancellingDeleteKeepsTheReading() {
        data.seed(125, 82, ago = 1, unit = HOURS)

        history.waitForReading("125/82").tapDeleteOnFirstRow().cancelDialog().assertRowCount(1)
        assertEquals(1, data.stored().size)
    }

    @Test
    fun deleteFromTheEditScreen() {
        data.seed(140, 92, ago = 2, unit = HOURS)

        history.waitForReading("140/92").openReading("140/92")
        form.deleteAndConfirm()
        history.waitForDeletedMessage()
        assertTrue(data.stored().isEmpty())
    }

    @Test
    fun showsTheZoneOfReadingsRecordedElsewhere() {
        val other = if (ZoneId.systemDefault().id == "Pacific/Auckland") ZoneId.of("Europe/Lisbon") else ZoneId.of("Pacific/Auckland")
        data.seed(118, 76, ago = 1, unit = HOURS, zone = other)

        history.waitForReading("(${other.id})")
    }

    @Test
    fun deleteAllDataNeedsTwoConfirmations() {
        data.seed(120, 80, ago = 1, unit = HOURS)
        data.seed(122, 81, ago = 2, unit = HOURS)

        history.waitForReading("120/80").openAbout()
        about.deleteAllDataWithBothConfirmations()
        history.waitForEmptyState()
        assertTrue(data.stored().isEmpty())
    }
}
