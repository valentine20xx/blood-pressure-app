package dev.bplog.app.data.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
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
            }
        }
    }

    private companion object {
        val RULE_GREY = Color.rgb(0x99, 0x99, 0x99)
    }
}
