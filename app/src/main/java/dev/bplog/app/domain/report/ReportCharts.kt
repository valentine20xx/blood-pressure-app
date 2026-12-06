package dev.bplog.app.domain.report

import dev.bplog.app.domain.model.ExportRequest
import dev.bplog.app.domain.model.Reading
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Chart data for the report (specs/004-pdf-report research D4, D6). Like the Summary screen,
 * only readings with systolic and diastolic count, and the pulse chart uses those of them that
 * have a pulse. Above [MAX_POINTS] readings, points become day, week or month averages, rounded
 * half up; the report says so in the chart's caption.
 */
object ReportCharts {
    const val MAX_POINTS = 200
    private const val GRID = 20
    private val THRESHOLDS = listOf(140, 90)

    fun bpChart(readings: List<Reading>, range: ExportRequest, zone: ZoneId, locale: Locale): ReportChart? {
        val counted = readings.filter { it.systolic != null && it.diastolic != null }
        if (counted.size < 2) return null
        val (bucket, groups) = bucketize(counted, zone, locale)
        val systolic = groups.map { g -> ChartPoint(meanTime(g), averageHalfUp(g.map { it.systolic!! })) }
        val diastolic = groups.map { g -> ChartPoint(meanTime(g), averageHalfUp(g.map { it.diastolic!! })) }
        val low = minOf(diastolic.minOf { it.value }, THRESHOLDS.min())
        val high = maxOf(systolic.maxOf { it.value }, THRESHOLDS.max())
        return chart(
            bucket,
            listOf(ChartSeries(ChartSeriesKind.SYSTOLIC, systolic), ChartSeries(ChartSeriesKind.DIASTOLIC, diastolic)),
            low, high, THRESHOLDS, range, zone, locale,
        )
    }

    fun pulseChart(readings: List<Reading>, range: ExportRequest, zone: ZoneId, locale: Locale): ReportChart? {
        val counted = readings.filter { it.systolic != null && it.diastolic != null && it.pulse != null }
        if (counted.size < 2) return null
        val (bucket, groups) = bucketize(counted, zone, locale)
        val pulse = groups.map { g -> ChartPoint(meanTime(g), averageHalfUp(g.map { it.pulse!! })) }
        return chart(
            bucket, listOf(ChartSeries(ChartSeriesKind.PULSE, pulse)),
            pulse.minOf { it.value }, pulse.maxOf { it.value }, emptyList(), range, zone, locale,
        )
    }

    private fun chart(
        bucket: ChartBucket,
        series: List<ChartSeries>,
        low: Int,
        high: Int,
        thresholds: List<Int>,
        range: ExportRequest,
        zone: ZoneId,
        locale: Locale,
    ): ReportChart {
        val yMin = Math.floorDiv(low, GRID) * GRID
        val yMax = maxOf(-Math.floorDiv(-high, GRID) * GRID, yMin + GRID)
        val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        return ReportChart(
            bucket = bucket,
            series = series,
            startMillis = range.from.atStartOfDay(zone).toInstant().toEpochMilli(),
            endMillis = range.to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            yMin = yMin,
            yMax = yMax,
            thresholds = thresholds,
            startLabel = range.from.format(dateFormat),
            endLabel = range.to.format(dateFormat),
        )
    }

    /**
     * Each reading on its own when there are at most [MAX_POINTS]; otherwise the first of day,
     * week and month (in the phone's zone) that gives at most [MAX_POINTS] groups, month always
     * last. Groups are in time order.
     */
    private fun bucketize(readings: List<Reading>, zone: ZoneId, locale: Locale): Pair<ChartBucket, List<List<Reading>>> {
        val sorted = readings.sortedWith(compareBy<Reading> { it.measuredAt }.thenBy { it.id })
        if (sorted.size <= MAX_POINTS) return ChartBucket.NONE to sorted.map { listOf(it) }
        val firstDay = WeekFields.of(locale).firstDayOfWeek
        val keys: List<Pair<ChartBucket, (LocalDate) -> LocalDate>> = listOf(
            ChartBucket.DAY to { d -> d },
            ChartBucket.WEEK to { d -> d.with(TemporalAdjusters.previousOrSame(firstDay)) },
            ChartBucket.MONTH to { d -> d.withDayOfMonth(1) },
        )
        for ((bucket, key) in keys) {
            val groups = sorted.groupBy { key(it.measuredAt.atZone(zone).toLocalDate()) }.values.toList()
            if (groups.size <= MAX_POINTS || bucket == ChartBucket.MONTH) return bucket to groups
        }
        error("unreachable")
    }

    /** A group's point sits at the mean time of its readings. */
    private fun meanTime(group: List<Reading>): Long = group.sumOf { it.measuredAt.toEpochMilli() } / group.size

    /** Same rounding as the Summary screen (ReadingStats): half up on positive values. */
    private fun averageHalfUp(values: List<Int>): Int {
        val sum = values.sumOf { it.toLong() }
        val n = values.size.toLong()
        return ((2 * sum + n) / (2 * n)).toInt()
    }
}
