package dev.bplog.app.domain.report

import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.ExportRequest
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.util.Error
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** What to report on (specs/004-pdf-report data-model.md "ReportRequest"). */
data class ReportRequest(
    /** Inclusive local dates, judged per reading in its own zone (001 data-model "ExportRequest"). */
    val range: ExportRequest,
    val createdAt: Instant,
    /** The phone's current zone: "Created on" and the offset rule (research D7). */
    val zone: ZoneId,
    val locale: Locale,
)

/**
 * Display strings for the PDF, resolved from Android resources by the UI layer so the domain
 * has no Android types (data-model.md "ReportLabels"). Plurals and formats are functions.
 */
data class ReportLabels(
    val title: String,
    val period: (from: String, to: String) -> String,
    val createdOn: (String) -> String,
    val readingCount: (Int) -> String,
    val tableHeading: String,
    val pageOf: (page: Int, total: Int) -> String,
    /** Column headings in table order: time, sys, dia, pulse, category, arm, position, photo, note. */
    val columns: List<String>,
    val yes: String,
    val category: (BpCategory) -> String,
    val arm: (Arm) -> String,
    val position: (Position) -> String,
) {
    init {
        require(columns.size == ReportLayout.COLUMN_WIDTHS.size) { "Expected ${ReportLayout.COLUMN_WIDTHS.size} columns" }
    }
}

/** One table row: display strings in column order; empty strings for missing values (FR-011). */
data class ReportRow(val readingId: Long, val cells: List<String>)

/** Everything the report says, before it is laid out on pages (data-model.md "ReportContent"). */
data class ReportContent(
    val title: String,
    val periodText: String,
    val createdText: String,
    /** Summary lines under the header, in order. */
    val summaryLines: List<String>,
    val tableHeading: String,
    val columns: List<String>,
    /** Every reading in range, newest first (FR-009). */
    val rows: List<ReportRow>,
    /** Readings in range, with or without values. */
    val totalCount: Int,
)

/** Fonts used in the PDF (research D8). Sizes in points. */
enum class ReportTextStyle(val size: Float, val bold: Boolean) {
    TITLE(18f, true),
    HEADING(13f, true),
    BODY(10f, false),
    TABLE_HEADER(8.5f, true),
    TABLE(8.5f, false),
    FOOTER(8f, false),
    ;

    /** Distance from one line's top to the next. */
    val lineHeight: Float get() = size * 1.25f
}

/** Measures text widths in points. The renderer measures with real fonts; tests use a fake. */
fun interface TextMeasurer {
    fun width(text: String, style: ReportTextStyle): Float
}

/** Something drawn on a page. Coordinates in points from the page's top-left corner. */
sealed interface ReportItem {
    /** One line of text; [top] is the top of the line box, so [top] + style.lineHeight is its bottom. */
    data class Text(val x: Float, val top: Float, val text: String, val style: ReportTextStyle) : ReportItem

    /** A thin rule, such as a table row separator. */
    data class Rule(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val heavy: Boolean = false) : ReportItem
}

data class ReportPage(val items: List<ReportItem>)

/** The laid-out report (data-model.md "ReportDocument"). */
data class ReportDocument(val pageWidth: Float, val pageHeight: Float, val pages: List<ReportPage>)

/** specs/004-pdf-report data-model.md "ReportError". */
enum class ReportError : Error {
    INVALID_RANGE,
    NOTHING_TO_REPORT,
    DISK_FULL,
    UNKNOWN,
}

/** Page geometry (research D2, D7). */
object ReportLayout {
    /** Fits inside both A4 (595 × 842) and US Letter (612 × 792). */
    const val PAGE_WIDTH = 595f
    const val PAGE_HEIGHT = 792f
    const val MARGIN = 36f
    const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN

    /** Table columns, summing to [CONTENT_WIDTH]. */
    val COLUMN_WIDTHS = listOf(92f, 30f, 30f, 32f, 92f, 36f, 44f, 30f, 137f)

    /** Space inside a cell, on each side. */
    const val CELL_PADDING = 3f

    fun fileName(range: ExportRequest): String = "bp-log-report_${range.from}_${range.to}.pdf"
}
