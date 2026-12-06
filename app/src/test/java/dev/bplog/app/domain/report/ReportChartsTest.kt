package dev.bplog.app.domain.report

import dev.bplog.app.domain.model.ExportRequest
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Reading
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * specs/004-pdf-report contracts/domain-api.md "ReportCharts", research D4, D6 (data-model.md
 * ReportChart.bucket, ReportChart.points, ReportChart.yMin, ReportChart.yMax).
 */
class ReportChartsTest {

    private val zone = ZoneId.of("Europe/Berlin")
    private val start: Instant = LocalDate.of(2010, 1, 1).atTime(8, 0).atZone(zone).toInstant()
    private var nextId = 1L

    private fun reading(at: Instant, systolic: Int? = 120, diastolic: Int? = 80, pulse: Int? = null, photo: Boolean = false) = Reading(
        id = nextId++, systolic = systolic, diastolic = diastolic, pulse = pulse, measuredAt = at, zoneId = zone,
        arm = null, position = null, note = null, createdAt = at, updatedAt = at,
        photo = if (photo) PhotoRef("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg") else null,
    )

    /** [count] readings, [perDay] a day, starting on 1 Jan 2010. */
    private fun series(count: Int, perDay: Int = 1, pulse: Int? = null) = (0 until count).map { i ->
        reading(start.plus(Duration.ofDays((i / perDay).toLong())).plus(Duration.ofMinutes((i % perDay) * 30L)), pulse = pulse)
    }

    private fun range(readings: List<Reading>) = ExportRequest(
        readings.minOf { it.measuredAt.atZone(zone).toLocalDate() },
        readings.maxOf { it.measuredAt.atZone(zone).toLocalDate() },
    )

    private fun bp(readings: List<Reading>) = ReportCharts.bpChart(readings, range(readings), zone, Locale.UK)
    private fun pulse(readings: List<Reading>) = ReportCharts.pulseChart(readings, range(readings), zone, Locale.UK)

    private fun ReportChart.points(kind: ChartSeriesKind) = series.single { it.kind == kind }.points

    @Test
    fun upTo200ReadingsArePlottedOneByOne() {
        val chart = assertNotNull(bp(series(200)))
        assertEquals(ChartBucket.NONE, chart.bucket)
        assertEquals(200, chart.points(ChartSeriesKind.SYSTOLIC).size)
        assertEquals(200, chart.points(ChartSeriesKind.DIASTOLIC).size)
        assertEquals(listOf(140, 90), chart.thresholds)
    }

    @Test
    fun moreThan200ReadingsOnFewerDaysAreDailyAverages() {
        val chart = assertNotNull(bp(series(201, perDay = 2)))
        assertEquals(ChartBucket.DAY, chart.bucket)
        assertEquals(101, chart.points(ChartSeriesKind.SYSTOLIC).size)
    }

    @Test
    fun aLongHistoryUsesWeeksThenMonths() {
        assertEquals(ChartBucket.WEEK, assertNotNull(bp(series(1000))).bucket)
        val monthly = assertNotNull(bp(series(5000)))
        assertEquals(ChartBucket.MONTH, monthly.bucket)
        assertEquals(165, monthly.points(ChartSeriesKind.SYSTOLIC).size) // Jan 2010 to Sep 2023
    }

    @Test
    fun bucketAveragesAreRoundedHalfUp() {
        val day1 = listOf(reading(start, 121, 80), reading(start.plusSeconds(600), 122, 81))
        val chart = assertNotNull(bp(day1 + series(199).map { it.copy(measuredAt = it.measuredAt.plus(Duration.ofDays(1))) }))
        assertEquals(ChartBucket.DAY, chart.bucket)
        val first = chart.points(ChartSeriesKind.SYSTOLIC).first()
        assertEquals(122, first.value)
        assertEquals(81, chart.points(ChartSeriesKind.DIASTOLIC).first().value)
        assertEquals(start.plusSeconds(300).toEpochMilli(), first.timeMillis)
    }

    @Test
    fun valueAxisIsMultiplesOf20AroundTheDataAndTheThresholds() {
        val low = assertNotNull(bp(listOf(reading(start, 120, 80), reading(start.plusSeconds(60), 130, 85))))
        assertEquals(80, low.yMin)
        assertEquals(140, low.yMax)
        val high = assertNotNull(bp(listOf(reading(start, 185, 115), reading(start.plusSeconds(60), 95, 55))))
        assertEquals(40, high.yMin)
        assertEquals(200, high.yMax)
    }

    @Test
    fun timeAxisCoversTheWholeRange() {
        val readings = series(3)
        val chart = assertNotNull(bp(readings))
        assertEquals(LocalDate.of(2010, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli(), chart.startMillis)
        assertEquals(LocalDate.of(2010, 1, 4).atStartOfDay(zone).toInstant().toEpochMilli(), chart.endMillis)
        assertEquals("1 Jan 2010", chart.startLabel)
        assertEquals("3 Jan 2010", chart.endLabel)
    }

    @Test
    fun fewerThanTwoReadingsWithValuesGiveNoChart() {
        assertNull(bp(listOf(reading(start))))
        assertNull(bp(listOf(reading(start), reading(start.plusSeconds(60), null, null, photo = true))))
    }

    @Test
    fun pulseChartUsesReadingsWithBloodPressureValuesAndAPulse() {
        val readings = listOf(
            reading(start, pulse = 61),
            reading(start.plusSeconds(60), pulse = 79),
            reading(start.plusSeconds(120)), // no pulse
            reading(start.plusSeconds(180), null, null, pulse = 100, photo = true), // no BP values
        )
        val chart = assertNotNull(pulse(readings))
        assertEquals(listOf(61, 79), chart.points(ChartSeriesKind.PULSE).map { it.value })
        assertEquals(60, chart.yMin)
        assertEquals(80, chart.yMax)
        assertEquals(emptyList(), chart.thresholds)
    }

    @Test
    fun pulseChartNeedsTwoPulses() {
        assertNull(pulse(listOf(reading(start, pulse = 61), reading(start.plusSeconds(60)))))
    }

    @Test
    fun pulseIsBucketedOnItsOwnCount() {
        assertEquals(ChartBucket.DAY, assertNotNull(pulse(series(300, perDay = 3, pulse = 70))).bucket)
    }
}
