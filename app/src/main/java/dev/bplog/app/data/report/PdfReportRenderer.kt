package dev.bplog.app.data.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import dev.bplog.app.domain.report.ChartSeriesKind
import dev.bplog.app.domain.report.ReportDocument
import dev.bplog.app.domain.report.ReportItem
import dev.bplog.app.domain.report.ReportPage
import dev.bplog.app.domain.report.ReportTextStyle
import dev.bplog.app.domain.report.TextMeasurer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.OutputStream

/**
 * Draws a laid-out [ReportDocument] into a PDF with the framework's [PdfDocument]
 * (specs/004-pdf-report research D1, D8, D12). Text is drawn as real text in reading order;
 * only black and greys are used. One PDF unit is one point, the unit of the layout.
 */
class PdfReportRenderer {

    private val textPaints: Map<ReportTextStyle, Paint> = ReportTextStyle.entries.associateWith { style ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = style.size
            typeface = if (style.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = RULE_GREY
        strokeWidth = 0.5f
    }
    private val heavyRulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        strokeWidth = 1f
    }

    /** Measures with the same fonts the renderer draws with, so wrapped lines fit. */
    val measurer = TextMeasurer { text, style -> textPaints.getValue(style).measureText(text) }

    /**
     * Writes [document] to [out]. Checks for cancellation between pages and reports each
     * finished page to [onProgress].
     */
    suspend fun render(document: ReportDocument, out: OutputStream, onProgress: (page: Int, of: Int) -> Unit) {
        val pdf = PdfDocument()
        try {
            val total = document.pages.size
            document.pages.forEachIndexed { index, page ->
                currentCoroutineContext().ensureActive()
                val info = PdfDocument.PageInfo.Builder(document.pageWidth.toInt(), document.pageHeight.toInt(), index + 1).create()
                val pdfPage = pdf.startPage(info)
                draw(pdfPage.canvas, page)
                pdf.finishPage(pdfPage)
                onProgress(index + 1, total)
            }
            currentCoroutineContext().ensureActive()
            pdf.writeTo(out)
        } finally {
            pdf.close()
        }
    }

    private fun draw(canvas: Canvas, page: ReportPage) {
        for (item in page.items) {
            when (item) {
                is ReportItem.Text -> {
                    val paint = textPaints.getValue(item.style)
                    // The layout gives the top of the line box; text is drawn on its baseline.
                    val leading = (item.style.lineHeight - (paint.descent() - paint.ascent())) / 2f
                    canvas.drawText(item.text, item.x, item.top + leading - paint.ascent(), paint)
                }
                is ReportItem.Rule ->
                    canvas.drawLine(item.x1, item.y1, item.x2, item.y2, if (item.heavy) heavyRulePaint else rulePaint)
                is ReportItem.Chart -> drawChart(canvas, item)
                is ReportItem.LegendSample -> {
                    val y = item.top + item.height / 2f
                    canvas.drawLine(item.x, y, item.x + item.width, y, linePaint(item.kind))
                    drawMarker(canvas, item.kind, item.x + item.width / 2f, y)
                }
                is ReportItem.Bar -> canvas.drawRect(item.x, item.top, item.x + item.width, item.top + item.height, barPaint)
            }
        }
    }

    /**
     * Axes with value labels and unit, a grid, dotted reference lines and the series, each with
     * its own line style and marker so nothing depends on color (research D6, D8).
     */
    private fun drawChart(canvas: Canvas, item: ReportItem.Chart) {
        val chart = item.chart
        val label = textPaints.getValue(ReportTextStyle.FOOTER)
        val left = item.x + Y_LABEL_WIDTH
        val right = item.x + item.width - 4f
        val top = item.top + UNIT_HEIGHT
        val bottom = item.top + item.height - X_LABEL_HEIGHT
        val span = (chart.endMillis - chart.startMillis).coerceAtLeast(1L).toFloat()
        val yRange = (chart.yMax - chart.yMin).coerceAtLeast(1).toFloat()
        fun x(t: Long) = left + (t - chart.startMillis) / span * (right - left)
        fun y(v: Int) = bottom - (v - chart.yMin) / yRange * (bottom - top)

        // Unit above the value labels.
        canvas.drawText(chart.unit, item.x, item.top - label.ascent(), label)

        // Grid with value labels.
        val step = chart.yStep
        var v = Math.floorDiv(chart.yMin + step - 1, step) * step
        while (v <= chart.yMax) {
            canvas.drawLine(left, y(v), right, y(v), gridPaint)
            val text = v.toString()
            canvas.drawText(text, left - 3f - label.measureText(text), y(v) - (label.ascent() + label.descent()) / 2f, label)
            v += step
        }
        canvas.drawLine(left, top, left, bottom, axisPaint)
        canvas.drawLine(left, bottom, right, bottom, axisPaint)

        chart.thresholds.forEach { canvas.drawLine(left, y(it), right, y(it), linePaint(ChartSeriesKind.THRESHOLD)) }

        for (series in chart.series) {
            val points = series.points.map { x(it.timeMillis) to y(it.value) }
            if (points.size >= 2) {
                val path = Path().apply {
                    moveTo(points.first().first, points.first().second)
                    points.drop(1).forEach { (px, py) -> lineTo(px, py) }
                }
                canvas.drawPath(path, linePaint(series.kind))
            }
            if (chart.pointCount <= MAX_MARKERS) points.forEach { (px, py) -> drawMarker(canvas, series.kind, px, py) }
        }

        // Date labels at both ends of the time axis.
        val labelY = bottom + 3f - label.ascent()
        canvas.drawText(chart.startLabel, left, labelY, label)
        canvas.drawText(chart.endLabel, right - label.measureText(chart.endLabel), labelY, label)
    }

    private fun linePaint(kind: ChartSeriesKind): Paint = when (kind) {
        ChartSeriesKind.SYSTOLIC -> systolicPaint
        ChartSeriesKind.DIASTOLIC -> diastolicPaint
        ChartSeriesKind.PULSE -> pulsePaint
        ChartSeriesKind.THRESHOLD -> thresholdPaint
    }

    /** Circle for systolic, square for diastolic, triangle for pulse; none for thresholds. */
    private fun drawMarker(canvas: Canvas, kind: ChartSeriesKind, cx: Float, cy: Float) {
        val r = MARKER_RADIUS
        when (kind) {
            ChartSeriesKind.SYSTOLIC -> canvas.drawCircle(cx, cy, r, markerPaint(Color.BLACK))
            ChartSeriesKind.DIASTOLIC -> canvas.drawRect(cx - r, cy - r, cx + r, cy + r, markerPaint(DARK_GREY))
            ChartSeriesKind.PULSE -> canvas.drawPath(
                Path().apply {
                    moveTo(cx, cy - r * 1.2f)
                    lineTo(cx + r * 1.1f, cy + r * 0.9f)
                    lineTo(cx - r * 1.1f, cy + r * 0.9f)
                    close()
                },
                markerPaint(Color.BLACK),
            )
            ChartSeriesKind.THRESHOLD -> Unit
        }
    }

    private fun markerPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    private fun stroke(color: Int, width: Float, dash: FloatArray? = null) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        strokeWidth = width
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        if (dash != null) pathEffect = DashPathEffect(dash, 0f)
    }

    private val systolicPaint = stroke(Color.BLACK, 1.4f)
    private val diastolicPaint = stroke(DARK_GREY, 1.4f, floatArrayOf(4f, 2.5f))
    private val pulsePaint = stroke(Color.BLACK, 1.2f)
    private val thresholdPaint = stroke(MID_GREY, 0.9f, floatArrayOf(1.2f, 2.2f))
    private val gridPaint = stroke(LIGHT_GREY, 0.4f)
    private val axisPaint = stroke(Color.BLACK, 0.8f)
    private val barPaint = markerPaint(MID_GREY)

    private companion object {
        val RULE_GREY = Color.rgb(0x99, 0x99, 0x99)
        val DARK_GREY = Color.rgb(0x55, 0x55, 0x55)
        val MID_GREY = Color.rgb(0x9E, 0x9E, 0x9E)
        val LIGHT_GREY = Color.rgb(0xDD, 0xDD, 0xDD)
        const val Y_LABEL_WIDTH = 28f
        const val UNIT_HEIGHT = 17f
        const val X_LABEL_HEIGHT = 13f
        const val MARKER_RADIUS = 1.9f

        /** Above this many points, markers are left out and line styles alone tell series apart. */
        const val MAX_MARKERS = 150
    }
}
