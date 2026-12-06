package dev.bplog.app.domain.report

import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.util.Result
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
            .map { row(it, labels, rowTimeFormat) }

        return Result.Success(
            ReportContent(
                title = labels.title,
                periodText = labels.period(range.from.format(dateFormat), range.to.format(dateFormat)),
                createdText = labels.createdOn(request.createdAt.atZone(request.zone).format(createdFormat)),
                summaryLines = listOf(labels.readingCount(inRange.size)),
                tableHeading = labels.tableHeading,
                columns = labels.columns,
                rows = rows,
                totalCount = inRange.size,
            ),
        )
    }

    private fun row(r: Reading, labels: ReportLabels, timeFormat: DateTimeFormatter) = ReportRow(
        readingId = r.id,
        cells = listOf(
            r.measuredAt.atZone(r.zoneId).format(timeFormat),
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
