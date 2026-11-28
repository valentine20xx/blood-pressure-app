package dev.bplog.app.ui

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.bplog.app.MainActivity
import dev.bplog.app.ui.robots.EditReadingRobot
import dev.bplog.app.ui.robots.HistoryRobot
import dev.bplog.app.ui.robots.TestData
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Spec user story 1 acceptance scenarios (quickstart.md "US1"). */
@RunWith(AndroidJUnit4::class)
class AddReadingFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val data = TestData()
    private val history by lazy { HistoryRobot(compose) }
    private val form by lazy { EditReadingRobot(compose) }

    @Before
    fun clearData() {
        data.clear()
        compose.waitForIdle()
    }

    @Test
    fun savesAReadingInTwoInteractionsAndShowsItInHistory() {
        history.tapAddReading() // interaction 1
        form.assertOpen().typeValues("128", "82", "70").save() // interaction 2: Save
        history.waitForSavedMessage().assertReadingShown("128/82").assertCategoryShown("Normal")

        val stored = data.stored().single()
        assertEquals(128, stored.systolic)
        assertEquals(82, stored.diastolic)
        assertEquals(70, stored.pulse)
        val ageSeconds = Duration.between(stored.measuredAt, Instant.now()).seconds
        assertTrue(ageSeconds in 0..120, "measuredAt should default to now, was $ageSeconds s ago")
    }

    @Test
    fun rejectsSystolicNotAboveDiastolicAndKeepsValues() {
        history.tapAddReading()
        form.typeValues("80", "120").save()
            .assertMessage("Systolic must be higher than diastolic")
            .assertOpen()
            .assertFieldValue("80")
            .assertFieldValue("120")
        assertTrue(data.stored().isEmpty())
    }

    @Test
    fun rejectsOutOfRangeSystolicWithTheAcceptedRange() {
        history.tapAddReading()
        form.typeValues("300", "80").save().assertMessage("Systolic must be between 60 and 260 mmHg")
        assertTrue(data.stored().isEmpty())
    }

    @Test
    fun savesWithoutOptionalDetails() {
        history.tapAddReading()
        form.typeValues("118", "76").save()
        history.waitForReading("118/76")

        val stored = data.stored().single()
        assertNull(stored.pulse)
        assertNull(stored.arm)
        assertNull(stored.position)
        assertNull(stored.note)
    }

    @Test
    fun readingIsStillListedAfterTheActivityIsRecreated() {
        history.tapAddReading()
        form.typeValues("131", "86").save()
        history.waitForReading("131/86")

        compose.activityRule.scenario.recreate()

        history.waitForReading("131/86").assertReadingShown("131/86")
    }

    @Test
    fun emptyHistoryInvitesTheFirstReading() {
        history.waitForEmptyState()
    }
}
