package dev.bplog.app.domain.report

import dev.bplog.app.domain.report.ReportLayout.CELL_PADDING
import dev.bplog.app.domain.report.ReportLayout.COLUMN_WIDTHS
import dev.bplog.app.domain.report.ReportLayout.CONTENT_WIDTH
import dev.bplog.app.domain.report.ReportLayout.MARGIN
import dev.bplog.app.domain.report.ReportLayout.PAGE_HEIGHT
import dev.bplog.app.domain.report.ReportLayout.PAGE_WIDTH

/**
 * Lays [ReportContent] out on fixed pages (specs/004-pdf-report research D3, D9): the summary
 * first, then the reading table on new pages with the column headings at the top of each. Text
 * is wrapped with [measurer], so nothing is wider than its column, and a row is never split.
 */
class ReportPaginator(private val measurer: TextMeasurer) {

    private val columnX: List<Float> = COLUMN_WIDTHS.runningFold(MARGIN) { x, w -> x + w }.dropLast(1)

    fun paginate(content: ReportContent): ReportDocument {
        val pages = mutableListOf<ReportPage>()
        var page = PageBuilder()

        fun newPage() {
            pages += page.build()
            page = PageBuilder()
        }

        // Summary.
        page.text(content.title, ReportTextStyle.TITLE)
        page.gap(4f)
        page.text(content.periodText, ReportTextStyle.BODY)
        page.text(content.createdText, ReportTextStyle.BODY)
        page.gap(10f)
        for (line in content.summaryLines) {
            for (wrapped in wrap(line, CONTENT_WIDTH, ReportTextStyle.BODY)) {
                if (!page.fits(ReportTextStyle.BODY.lineHeight)) newPage()
                page.text(wrapped, ReportTextStyle.BODY)
            }
        }

        // Reading table, always on its own pages.
        newPage()
        page.text(content.tableHeading, ReportTextStyle.HEADING)
        page.gap(6f)
        val header = cellLines(content.columns, ReportTextStyle.TABLE_HEADER)
        page.tableRow(header, ReportTextStyle.TABLE_HEADER, heavyRule = true)
        for (row in content.rows) {
            val lines = cellLines(row.cells, ReportTextStyle.TABLE)
            if (!page.fits(rowHeight(lines, ReportTextStyle.TABLE)) && page.hasRows) {
                newPage()
                page.tableRow(header, ReportTextStyle.TABLE_HEADER, heavyRule = true)
            }
            page.tableRow(lines, ReportTextStyle.TABLE, heavyRule = false)
        }
        pages += page.build()

        return ReportDocument(PAGE_WIDTH, PAGE_HEIGHT, pages)
    }

    private fun cellLines(cells: List<String>, style: ReportTextStyle): List<List<String>> =
        cells.mapIndexed { i, cell -> wrap(cell, COLUMN_WIDTHS[i] - 2 * CELL_PADDING, style) }

    private fun rowHeight(lines: List<List<String>>, style: ReportTextStyle): Float =
        maxOf(1, lines.maxOf { it.size }) * style.lineHeight + 2 * CELL_PADDING

    /**
     * Splits [text] into lines no wider than [width]: at line breaks, then between words, and
     * inside a word only when the word alone is too wide. Empty text gives no lines.
     */
    internal fun wrap(text: String, width: Float, style: ReportTextStyle): List<String> {
        if (text.isEmpty()) return emptyList()
        fun fits(s: String) = measurer.width(s, style) <= width
        val lines = mutableListOf<String>()
        for (paragraph in text.split('\n')) {
            var current = ""
            for (word in paragraph.split(' ').filter { it.isNotEmpty() }) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (fits(candidate)) {
                    current = candidate
                    continue
                }
                if (current.isNotEmpty()) lines += current
                var rest = word
                while (!fits(rest)) {
                    var end = rest.length - 1
                    while (end > 1 && !fits(rest.substring(0, end))) end--
                    lines += rest.substring(0, end)
                    rest = rest.substring(end)
                }
                current = rest
            }
            lines += current
        }
        return lines.dropLastWhile { it.isEmpty() }
    }

    /** Collects one page's items from the top margin down. */
    private inner class PageBuilder {
        private val items = mutableListOf<ReportItem>()
        private var y = MARGIN
        var hasRows = false
            private set

        fun fits(height: Float): Boolean = y + height <= BOTTOM

        fun gap(height: Float) {
            y += height
        }

        fun text(text: String, style: ReportTextStyle) {
            if (text.isNotEmpty()) items += ReportItem.Text(MARGIN, y, text, style)
            y += style.lineHeight
        }

        fun tableRow(lines: List<List<String>>, style: ReportTextStyle, heavyRule: Boolean) {
            lines.forEachIndexed { column, cellLines ->
                cellLines.forEachIndexed { i, line ->
                    if (line.isNotEmpty()) {
                        items += ReportItem.Text(columnX[column] + CELL_PADDING, y + CELL_PADDING + i * style.lineHeight, line, style)
                    }
                }
            }
            y += rowHeight(lines, style)
            items += ReportItem.Rule(MARGIN, y, PAGE_WIDTH - MARGIN, y, heavy = heavyRule)
            if (!heavyRule) hasRows = true
        }

        fun build() = ReportPage(items.toList())
    }

    companion object {
        /** Room kept free at the bottom of every page for the footer (research D9). */
        const val FOOTER_SPACE = 18f
        const val BOTTOM = PAGE_HEIGHT - MARGIN - FOOTER_SPACE
    }
}
