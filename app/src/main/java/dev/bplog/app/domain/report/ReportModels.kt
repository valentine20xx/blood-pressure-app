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
    // Summary page (user story 2; contracts/pdf-report.md "Page 1").
    val leftOut: (Int) -> String,
    val average: (systolic: Int, diastolic: Int) -> String,
    val averagePulse: (Int) -> String,
    val ranges: (minSys: Int, maxSys: Int, minDia: Int, maxDia: Int) -> String,
    val bpChartTitle: String,
    val pulseChartTitle: String,
    val notEnoughData: String,
    val noPulse: String,
    val systolic: String,
    val diastolic: String,
    val thresholds: String,
    val pulse: String,
    val unitMmHg: String,
    val unitBpm: String,
    /** Caption for averaged chart points; null for [ChartBucket.NONE]. */
    val bucketCaption: (ChartBucket) -> String?,
    val categoriesHeading: String,
    /** Names the ESH 2023 guideline and says categories are not a diagnosis (FR-012). */
    val categoryNote: String,
) {
    init {
        require(columns.size == ReportLayout.COLUMN_WIDTHS.size) { "Expected ${ReportLayout.COLUMN_WIDTHS.size} columns" }
    }
}

/** One table row: display strings in column order; empty strings for missing values (FR-011). */
data class ReportRow(val readingId: Long, val cells: List<String>)

/** How chart points were made (research D6). */
enum class ChartBucket { NONE, DAY, WEEK, MONTH }

/** What a chart line shows; the renderer gives each its own line style and marker (D6, D8). */
enum class ChartSeriesKind { SYSTOLIC, DIASTOLIC, PULSE, THRESHOLD }

data class ChartPoint(val timeMillis: Long, val value: Int)

data class ChartSeries(val kind: ChartSeriesKind, val points: List<ChartPoint>)

/** A chart's data and axes (data-model.md "ReportChart"). */
data class ReportChart(
    val bucket: ChartBucket,
    val series: List<ChartSeries>,
    val startMillis: Long,
    val endMillis: Long,
    val yMin: Int,
    val yMax: Int,
    /** Horizontal reference lines, such as the ESH 140/90 thresholds. */
    val thresholds: List<Int> = emptyList(),
    val startLabel: String = "",
    val endLabel: String = "",
    val unit: String = "",
) {
    /** Points per series; markers are left out above 150 (research D6). */
    val pointCount: Int get() = series.maxOfOrNull { it.points.size } ?: 0

    /** Grid step: 20, or 40 for a tall range. */
    val yStep: Int get() = if (yMax - yMin > 160) 40 else 20
}

data class ReportLegendItem(val label: String, val kind: ChartSeriesKind)

/** A chart with its title and legend, or the text that stands in for it. */
data class ReportChartSection(
    val title: String,
    val chart: ReportChart?,
    /** Shown instead of the chart when [chart] is null. */
    val emptyText: String,
    val legend: List<ReportLegendItem>,
    /** Says when points are averages. */
    val caption: String?,
)

data class ReportCategoryLine(val label: String, val count: Int)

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
    /** Readings without systolic and diastolic, left out of averages, charts and categories. */
    val leftOutCount: Int = 0,
    val chartSections: List<ReportChartSection> = emptyList(),
    val categoriesHeading: String = "",
    /** Lowest severity first; empty when no reading has values. */
    val categories: List<ReportCategoryLine> = emptyList(),
    val categoryNote: String = "",
    /** "Page n of m" for the footer (FR-015). */
    val pageOf: (page: Int, total: Int) -> String = { page, total -> "$page / $total" },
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

    /** A chart box; the renderer draws axes, labels and series inside it. */
    data class Chart(val x: Float, val top: Float, val width: Float, val height: Float, val chart: ReportChart) : ReportItem

    /** A short line sample with the series' style, for a legend. */
    data class LegendSample(val x: Float, val top: Float, val width: Float, val height: Float, val kind: ChartSeriesKind) : ReportItem

    /** A filled grey bar, for category counts. */
    data class Bar(val x: Float, val top: Float, val width: Float, val height: Float) : ReportItem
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
