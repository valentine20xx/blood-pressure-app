package dev.bplog.app.domain.report

import dev.bplog.app.domain.report.ReportLayout.CELL_PADDING
import dev.bplog.app.domain.report.ReportLayout.COLUMN_WIDTHS
import dev.bplog.app.domain.report.ReportLayout.CONTENT_WIDTH
import dev.bplog.app.domain.report.ReportLayout.MARGIN
import dev.bplog.app.domain.report.ReportLayout.PAGE_HEIGHT
import dev.bplog.app.domain.report.ReportLayout.PAGE_WIDTH

/**
 * Lays [ReportContent] out on fixed pages (specs/004-pdf-report research D3, D9): the summary,
 * charts and category counts first, each block kept whole, then the reading table on new pages with the column headings at the top of each. Text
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

        /** Starts a new page unless [height] still fits, so a block is never split. */
        fun keep(height: Float) {
            if (!page.fits(height) && !page.isEmpty) newPage()
        }

        // Summary (contracts/pdf-report.md "Page 1").
        page.text(content.title, ReportTextStyle.TITLE)
        page.gap(4f)
        page.text(content.periodText, ReportTextStyle.BODY)
        page.text(content.createdText, ReportTextStyle.BODY)
        page.gap(10f)
        for (line in content.summaryLines) {
            for (wrapped in wrap(line, CONTENT_WIDTH, ReportTextStyle.BODY)) {
                keep(ReportTextStyle.BODY.lineHeight)
                page.text(wrapped, ReportTextStyle.BODY)
            }
        }

        // Charts, each kept whole with its heading, legend and caption.
        for (section in content.chartSections) {
            val legend = legendRows(section.legend)
            val caption = section.caption?.let { wrap(it, CONTENT_WIDTH, ReportTextStyle.BODY) }.orEmpty()
            val empty = if (section.chart == null) wrap(section.emptyText, CONTENT_WIDTH, ReportTextStyle.BODY) else emptyList()
            val body = if (section.chart != null) {
                CHART_HEIGHT + LEGEND_GAP + legend.size * ReportTextStyle.BODY.lineHeight + caption.size * ReportTextStyle.BODY.lineHeight
            } else {
                empty.size * ReportTextStyle.BODY.lineHeight
            }
            page.gap(SECTION_GAP)
            keep(ReportTextStyle.HEADING.lineHeight + HEADING_GAP + body)
            page.text(section.title, ReportTextStyle.HEADING)
            page.gap(HEADING_GAP)
            if (section.chart != null) {
                page.chart(section.chart)
                page.gap(LEGEND_GAP)
                legend.forEach { page.legendRow(it) }
                caption.forEach { page.text(it, ReportTextStyle.BODY) }
            } else {
                empty.forEach { page.text(it, ReportTextStyle.BODY) }
            }
        }

        // Category counts with the ESH note, kept whole.
        if (content.categories.isNotEmpty()) {
            val labelLines = content.categories.map { wrap(it.label, CATEGORY_LABEL_WIDTH, ReportTextStyle.BODY) }
            val note = wrap(content.categoryNote, CONTENT_WIDTH, ReportTextStyle.BODY)
            val height = ReportTextStyle.HEADING.lineHeight + HEADING_GAP +
                labelLines.sumOf { (it.size * ReportTextStyle.BODY.lineHeight + CATEGORY_GAP).toDouble() }.toFloat() +
                HEADING_GAP + note.size * ReportTextStyle.BODY.lineHeight
            page.gap(SECTION_GAP)
            keep(height)
            page.text(content.categoriesHeading, ReportTextStyle.HEADING)
            page.gap(HEADING_GAP)
            val largest = content.categories.maxOf { it.count }.coerceAtLeast(1)
            content.categories.forEachIndexed { i, line -> page.categoryLine(labelLines[i], line.count, line.count.toFloat() / largest) }
            page.gap(HEADING_GAP)
            note.forEach { page.text(it, ReportTextStyle.BODY) }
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

        // Footers last, once the number of pages is known (FR-015).
        val footerLeft = "${content.title} · ${content.periodText}"
        val withFooters = pages.mapIndexed { i, p -> ReportPage(p.items + footer(footerLeft, content.pageOf(i + 1, pages.size))) }
        return ReportDocument(PAGE_WIDTH, PAGE_HEIGHT, withFooters)
    }

    /** Title and period on the left, "Page n of m" on the right, in the space kept free. */
    private fun footer(left: String, pageText: String): List<ReportItem> {
        val style = ReportTextStyle.FOOTER
        val top = PAGE_HEIGHT - MARGIN - style.lineHeight
        val pageWidth = measurer.width(pageText, style)
        val leftWidth = CONTENT_WIDTH - pageWidth - FOOTER_GAP
        // A very long period is shortened rather than run into the page number.
        val leftText = wrap(left, leftWidth, style).let { lines -> if (lines.size > 1) lines.first() + " …" else left }
        return listOf(
            ReportItem.Text(MARGIN, top, leftText, style),
            ReportItem.Text(PAGE_WIDTH - MARGIN - pageWidth, top, pageText, style),
        )
    }

    /** Legend entries flowed left to right, wrapping to a new row when the width is used up. */
    private fun legendRows(items: List<ReportLegendItem>): List<List<Pair<Float, ReportLegendItem>>> {
        val rows = mutableListOf<MutableList<Pair<Float, ReportLegendItem>>>()
        var x = 0f
        for (item in items) {
            val width = LEGEND_SAMPLE + LEGEND_TEXT_GAP + measurer.width(item.label, ReportTextStyle.BODY)
            if (rows.isEmpty() || (x > 0f && x + width > CONTENT_WIDTH)) {
                rows += mutableListOf<Pair<Float, ReportLegendItem>>()
                x = 0f
            }
            rows.last() += x to item
            x += width + LEGEND_ITEM_GAP
        }
        return rows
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

        val isEmpty: Boolean get() = items.isEmpty()

        fun text(text: String, style: ReportTextStyle) {
            if (text.isNotEmpty()) items += ReportItem.Text(MARGIN, y, text, style)
            y += style.lineHeight
        }

        fun chart(chart: ReportChart) {
            items += ReportItem.Chart(MARGIN, y, CONTENT_WIDTH, CHART_HEIGHT, chart)
            y += CHART_HEIGHT
        }

        fun legendRow(entries: List<Pair<Float, ReportLegendItem>>) {
            val lineHeight = ReportTextStyle.BODY.lineHeight
            for ((offset, item) in entries) {
                items += ReportItem.LegendSample(MARGIN + offset, y, LEGEND_SAMPLE, lineHeight, item.kind)
                items += ReportItem.Text(MARGIN + offset + LEGEND_SAMPLE + LEGEND_TEXT_GAP, y, item.label, ReportTextStyle.BODY)
            }
            y += lineHeight
        }

        /** Label (wrapped), count, then a bar whose length is [share] of the bar area. */
        fun categoryLine(label: List<String>, count: Int, share: Float) {
            val lineHeight = ReportTextStyle.BODY.lineHeight
            label.forEachIndexed { i, line -> items += ReportItem.Text(MARGIN, y + i * lineHeight, line, ReportTextStyle.BODY) }
            items += ReportItem.Text(MARGIN + CATEGORY_LABEL_WIDTH + 6f, y, count.toString(), ReportTextStyle.BODY)
            val barX = MARGIN + CATEGORY_BAR_OFFSET
            items += ReportItem.Bar(barX, y + 2f, (PAGE_WIDTH - MARGIN - barX) * share, lineHeight - 4f)
            y += label.size.coerceAtLeast(1) * lineHeight + CATEGORY_GAP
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

        const val FOOTER_GAP = 12f
        const val CHART_HEIGHT = 170f
        const val SECTION_GAP = 12f
        const val HEADING_GAP = 4f
        const val LEGEND_GAP = 4f
        const val LEGEND_SAMPLE = 22f
        const val LEGEND_TEXT_GAP = 4f
        const val LEGEND_ITEM_GAP = 14f
        const val CATEGORY_LABEL_WIDTH = 210f
        const val CATEGORY_BAR_OFFSET = 250f
        const val CATEGORY_GAP = 2f
    }
}
