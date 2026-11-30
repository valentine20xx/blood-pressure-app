package dev.bplog.app.ui.summary

import dev.bplog.app.R
import dev.bplog.app.domain.model.Period
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.fakes.FakeReadingLocalDataSource
import dev.bplog.app.fakes.FixedClock
import dev.bplog.app.fakes.MainDispatcherRule
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SummaryViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val clock = FixedClock()
    private val repo = FakeReadingLocalDataSource()

    private suspend fun add(systolic: Int, diastolic: Int, ago: Duration) {
        val at = clock.now.minus(ago)
        repo.add(
            Reading(
                systolic = systolic, diastolic = diastolic, pulse = null, measuredAt = at,
                zoneId = ZoneId.of("Europe/Berlin"), arm = null, position = null, note = null,
                createdAt = at, updatedAt = at,
            ),
        )
    }

    private fun viewModel() = SummaryViewModel(repo, clock.clock, clock.zoneProvider)

    private suspend fun SummaryViewModel.current(): SummaryState = state.first { !it.isLoading }

    @Test
    fun defaultPeriodIsThirtyDays() = runTest {
        add(120, 80, Duration.ofDays(10))
        add(140, 90, Duration.ofDays(45))
        val s = viewModel().current()
        assertEquals(Period.LAST_30_DAYS, s.period)
        assertEquals(1, s.summary.count)
    }

    @Test
    fun switchingPeriodUpdatesTheSummary() = runTest {
        add(120, 80, Duration.ofDays(1))
        add(130, 85, Duration.ofDays(2))
        add(140, 90, Duration.ofDays(3))
        add(180, 110, Duration.ofDays(20))
        val vm = viewModel()
        assertEquals(4, vm.current().summary.count)

        vm.onAction(SummaryAction.OnPeriodChange(Period.LAST_7_DAYS))
        val s = vm.current()
        assertEquals(Period.LAST_7_DAYS, s.period)
        assertEquals(3, s.summary.count)
        assertEquals(130, s.summary.avgSystolic)
        assertEquals(85, s.summary.avgDiastolic)
    }

    @Test
    fun chartIsOnlyShownWithAtLeastTwoReadings() = runTest {
        add(120, 80, Duration.ofDays(1))
        val vm = viewModel()
        assertFalse(vm.current().summary.enoughForTrend)
        assertNull(vm.current().chart)
        assertNull(vm.current().chartDescription)

        add(125, 82, Duration.ofDays(2))
        assertTrue(vm.current().summary.enoughForTrend)
        assertNotNull(vm.current().chart)
        assertNotNull(vm.current().chartDescription)
    }

    @Test
    fun chartPointsAreInPeriodAndOldestFirst() = runTest {
        add(120, 80, Duration.ofDays(1))
        add(130, 85, Duration.ofDays(5))
        add(150, 95, Duration.ofDays(40))
        val chart = assertNotNull(viewModel().current().chart)

        assertEquals(listOf(130, 120), chart.points.map { it.systolic })
        assertTrue(chart.points.zipWithNext().all { (a, b) -> a.timeMillis <= b.timeMillis })
        assertEquals(clock.now.minus(Duration.ofDays(30)).toEpochMilli(), chart.startMillis)
        assertEquals(clock.now.toEpochMilli(), chart.endMillis)
    }

    @Test
    fun chartRangeAlwaysShowsTheReferenceLinesWithMargin() = runTest {
        add(118, 76, Duration.ofDays(1))
        add(124, 79, Duration.ofDays(2))
        val chart = assertNotNull(viewModel().current().chart)
        // Reference lines at 90 and 140 must be inside, with a margin rounded to tens.
        assertEquals(60, chart.yMin)
        assertEquals(150, chart.yMax)
    }

    @Test
    fun chartRangeGrowsForHighValues() = runTest {
        add(185, 112, Duration.ofDays(1))
        add(176, 58, Duration.ofDays(2))
        val chart = assertNotNull(viewModel().current().chart)
        assertEquals(40, chart.yMin)
        assertEquals(200, chart.yMax)
    }

    @Test
    fun allTimeChartStartsAtTheFirstReading() = runTest {
        add(120, 80, Duration.ofDays(400))
        add(125, 82, Duration.ofDays(1))
        val vm = viewModel()
        vm.onAction(SummaryAction.OnPeriodChange(Period.ALL_TIME))
        val chart = assertNotNull(vm.current().chart)
        assertEquals(clock.now.minus(Duration.ofDays(400)).toEpochMilli(), chart.startMillis)
    }

    // Feature 002 (contracts/ui-navigation.md "Summary"; research P7).

    private suspend fun addPhotoOnly(ago: Duration) {
        val at = clock.now.minus(ago)
        repo.add(
            Reading(
                systolic = null, diastolic = null, pulse = null, measuredAt = at,
                zoneId = ZoneId.of("Europe/Berlin"), arm = null, position = null, note = null,
                createdAt = at, updatedAt = at, photo = PhotoRef("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg"),
            ),
        )
    }

    @Test
    fun readingsWithoutValuesAreLeftOutOfTheChartAndSaySo() = runTest {
        add(120, 80, Duration.ofDays(1))
        add(140, 90, Duration.ofDays(2))
        addPhotoOnly(Duration.ofDays(3))

        val s = viewModel().current()
        assertEquals(130, s.summary.avgSystolic)
        assertEquals(2, assertNotNull(s.chart).points.size)
        assertEquals(UiText.PluralResource(R.plurals.readings_without_values, 1, listOf(1)), s.excludedMessage)
    }

    @Test
    fun noMessageWhenNothingIsLeftOut() = runTest {
        add(120, 80, Duration.ofDays(1))
        assertNull(viewModel().current().excludedMessage)
    }

    @Test
    fun onlyPhotoReadingsInThePeriodStillExplainWhy() = runTest {
        addPhotoOnly(Duration.ofDays(1))
        addPhotoOnly(Duration.ofDays(2))

        val s = viewModel().current()
        assertEquals(0, s.summary.count)
        assertNull(s.chart)
        assertEquals(UiText.PluralResource(R.plurals.readings_without_values, 2, listOf(2)), s.excludedMessage)
    }
}
