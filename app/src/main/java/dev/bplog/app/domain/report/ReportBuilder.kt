package dev.bplog.app.domain.report

import dev.bplog.app.domain.ReadingStats
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.model.ReadingSummary
import dev.bplog.app.domain.util.Result
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Turns readings into what the report says (specs/004-pdf-report research D5, D7;
 * data-model.md "ReportContent", "ReportRow"). Values are printed exactly as stored; a missing
 * value is an empty cell, never "0" or a guess (FR-011, Constitution II).
 */
object ReportBuilder {

    fun build(readings: List<Reading>, request: ReportRequest, labels: ReportLabels): Result<ReportContent, ReportError> {
        val range = request.range
        if (!range.isValid) return Result.Error(ReportError.INVALID_RANGE)

        val inRange = readings.filter(range::contains)
        if (inRange.isEmpty()) return Result.Error(ReportError.NOTHING_TO_REPORT)

        val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(request.locale)
        val createdFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(request.locale)
        val rowTimeFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(request.locale)

        val rows = inRange
            .sortedWith(compareByDescending<Reading> { it.measuredAt }.thenByDescending { it.id })
            .map { row(it, labels, rowTimeFormat, request.zone) }

        // The same calculation as the Summary screen, so the numbers match (research D4).
        val summary = ReadingStats.summarize(inRange)

        return Result.Success(
            ReportContent(
                title = labels.title,
                periodText = labels.period(range.from.format(dateFormat), range.to.format(dateFormat)),
                createdText = labels.createdOn(request.createdAt.atZone(request.zone).format(createdFormat)),
                summaryLines = summaryLines(inRange.size, summary, labels),
                tableHeading = labels.tableHeading,
                columns = labels.columns,
                rows = rows,
                totalCount = inRange.size,
                leftOutCount = summary.excludedCount,
                chartSections = chartSections(inRange, request, labels),
                categoriesHeading = labels.categoriesHeading,
                categories = summary.categoryCounts.map { (category, count) -> ReportCategoryLine(labels.category(category), count) },
                categoryNote = labels.categoryNote,
                pageOf = labels.pageOf,
            ),
        )
    }

    /** contracts/pdf-report.md "Page 1" items 3 to 5. */
    private fun summaryLines(total: Int, summary: ReadingSummary, labels: ReportLabels): List<String> = buildList {
        add(labels.readingCount(total))
        if (summary.excludedCount > 0) add(labels.leftOut(summary.excludedCount))
        if (summary.avgSystolic != null && summary.avgDiastolic != null) add(labels.average(summary.avgSystolic, summary.avgDiastolic))
        summary.avgPulse?.let { add(labels.averagePulse(it)) }
        if (summary.minSystolic != null && summary.maxSystolic != null && summary.minDiastolic != null && summary.maxDiastolic != null) {
            add(labels.ranges(summary.minSystolic, summary.maxSystolic, summary.minDiastolic, summary.maxDiastolic))
        }
    }

    /** contracts/pdf-report.md "Page 1" items 6 and 7. */
    private fun chartSections(readings: List<Reading>, request: ReportRequest, labels: ReportLabels): List<ReportChartSection> {
        val bp = ReportCharts.bpChart(readings, request.range, request.zone, request.locale)?.copy(unit = labels.unitMmHg)
        val pulse = ReportCharts.pulseChart(readings, request.range, request.zone, request.locale)?.copy(unit = labels.unitBpm)
        val anyPulse = readings.any { it.hasValues && it.pulse != null }
        return listOf(
            ReportChartSection(
                title = labels.bpChartTitle,
                chart = bp,
                emptyText = labels.notEnoughData,
                legend = listOf(
                    ReportLegendItem(labels.systolic, ChartSeriesKind.SYSTOLIC),
                    ReportLegendItem(labels.diastolic, ChartSeriesKind.DIASTOLIC),
                    ReportLegendItem(labels.thresholds, ChartSeriesKind.THRESHOLD),
                ),
                caption = bp?.let { labels.bucketCaption(it.bucket) },
            ),
            ReportChartSection(
                title = labels.pulseChartTitle,
                chart = pulse,
                emptyText = if (anyPulse) labels.notEnoughData else labels.noPulse,
                legend = listOf(ReportLegendItem(labels.pulse, ChartSeriesKind.PULSE)),
                caption = pulse?.let { labels.bucketCaption(it.bucket) },
            ),
        )
    }

    /**
     * The local time the reading was taken, in its own zone; with " (UTC±hh:mm)" when that
     * offset differs from the phone's current zone at the same instant (research D7, FR-018).
     */
    private fun time(r: Reading, format: DateTimeFormatter, phoneZone: ZoneId): String {
        val local = r.measuredAt.atZone(r.zoneId)
        val text = local.format(format)
        if (local.offset == phoneZone.rules.getOffset(r.measuredAt)) return text
        val offset = if (local.offset == ZoneOffset.UTC) "+00:00" else local.offset.id
        return "$text (UTC$offset)"
    }

    private fun row(r: Reading, labels: ReportLabels, timeFormat: DateTimeFormatter, phoneZone: ZoneId) = ReportRow(
        readingId = r.id,
        cells = listOf(
            time(r, timeFormat, phoneZone),
            r.systolic?.toString().orEmpty(),
            r.diastolic?.toString().orEmpty(),
            r.pulse?.toString().orEmpty(),
            r.category?.let(labels.category).orEmpty(),
            r.arm?.let(labels.arm).orEmpty(),
            r.position?.let(labels.position).orEmpty(),
            // Only whether there is a photo; photos never go into the report (FR-013).
            if (r.photo != null) labels.yes else "",
            r.note.orEmpty(),
        ),
    )
}
