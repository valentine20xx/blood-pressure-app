package dev.bplog.app.domain.report

import dev.bplog.app.fakes.FixedWidthMeasurer
import dev.bplog.app.fakes.testReportLabels
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * specs/004-pdf-report contracts/domain-api.md "ReportPaginator", research D3, D7, D9. A fixed
 * width per character makes line breaks predictable.
 */
class ReportPaginatorTest {

    private val measurer = FixedWidthMeasurer()
    private val paginator = ReportPaginator(measurer)
    private val labels = testReportLabels()

    private val columnX: List<Float> =
        ReportLayout.COLUMN_WIDTHS.runningFold(ReportLayout.MARGIN) { x, w -> x + w }.dropLast(1)

    private fun row(i: Int, note: String = "") = ReportRow(
        readingId = i.toLong(),
        cells = listOf("row-$i", "120", "80", "60", "Optimal", "Left", "Sitting", "", note),
    )

    private fun content(
        rows: List<ReportRow>,
        summaryLines: List<String> = listOf(labels.readingCount(rows.size)),
        chartSections: List<ReportChartSection> = emptyList(),
        categories: List<ReportCategoryLine> = emptyList(),
    ) = ReportContent(
        title = labels.title,
        periodText = "1 Nov 2026 – 30 Nov 2026",
        createdText = "Created on 6 Dec 2026, 11:00",
        summaryLines = summaryLines,
        tableHeading = labels.tableHeading,
        columns = labels.columns,
        rows = rows,
        totalCount = rows.size,
        chartSections = chartSections,
        categoriesHeading = labels.categoriesHeading,
        categories = categories,
        categoryNote = labels.categoryNote,
        pageOf = labels.pageOf,
    )

    private val chart = ReportChart(
        bucket = ChartBucket.NONE,
        series = listOf(
            ChartSeries(ChartSeriesKind.SYSTOLIC, listOf(ChartPoint(0, 120), ChartPoint(1000, 130))),
            ChartSeries(ChartSeriesKind.DIASTOLIC, listOf(ChartPoint(0, 80), ChartPoint(1000, 85))),
        ),
        startMillis = 0, endMillis = 1000, yMin = 80, yMax = 140, thresholds = listOf(140, 90), unit = "mmHg",
    )

    private val bpSection = ReportChartSection(
        title = labels.bpChartTitle, chart = chart, emptyText = labels.notEnoughData,
        legend = listOf(
            ReportLegendItem(labels.systolic, ChartSeriesKind.SYSTOLIC),
            ReportLegendItem(labels.diastolic, ChartSeriesKind.DIASTOLIC),
            ReportLegendItem(labels.thresholds, ChartSeriesKind.THRESHOLD),
        ),
        caption = "Each point is a daily average.",
    )

    private val emptyPulse = ReportChartSection(labels.pulseChartTitle, null, labels.noPulse, emptyList(), null)

    private val categories = listOf(ReportCategoryLine("Optimal", 10), ReportCategoryLine("Grade 1 hypertension", 5))

    /** Body texts, without the footer. */
    private fun ReportPage.texts() = items.filterIsInstance<ReportItem.Text>().filter { it.style != ReportTextStyle.FOOTER }

    private fun ReportPage.footer() = items.filterIsInstance<ReportItem.Text>().filter { it.style == ReportTextStyle.FOOTER }

    /** The page index and item of each row's first cell, in document order. */
    private fun ReportDocument.rowStarts(): List<Pair<Int, ReportItem.Text>> =
        pages.flatMapIndexed { index, page -> page.texts().filter { it.text.startsWith("row-") }.map { index to it } }

    @Test
    fun oneReadingGivesASummaryPageAndATablePage() {
        val doc = paginator.paginate(content(listOf(row(1))))
        assertEquals(2, doc.pages.size)
        assertEquals(ReportLayout.PAGE_WIDTH, doc.pageWidth)
        assertEquals(ReportLayout.PAGE_HEIGHT, doc.pageHeight)

        val first = doc.pages[0].texts().map { it.text }
        assertEquals(listOf(labels.title, "1 Nov 2026 – 30 Nov 2026", "Created on 6 Dec 2026, 11:00", "1 reading"), first)

        val table = doc.pages[1].texts().map { it.text }
        assertTrue(table.containsAll(listOf("Readings", "Date and time", "Note", "row-1", "Optimal")))
    }

    @Test
    fun everyRowIsOnExactlyOnePageInOrder() {
        val doc = paginator.paginate(content((1..1000).map { row(it) }))
        val starts = doc.rowStarts()
        assertEquals((1..1000).map { "row-$it" }, starts.map { it.second.text })
        assertTrue(doc.pages.size > 10)
    }

    @Test
    fun columnHeadingsAreAtTheTopOfEveryTablePage() {
        val doc = paginator.paginate(content((1..1000).map { row(it) }))
        doc.pages.drop(1).forEachIndexed { i, page ->
            val heading = page.texts().firstOrNull { it.text == "Date and time" && it.style == ReportTextStyle.TABLE_HEADER }
                ?: error("No column headings on table page ${i + 2}")
            val firstRow = page.texts().filter { it.text.startsWith("row-") }.minOf { it.top }
            assertTrue(heading.top < firstRow, "Headings must be above the rows on page ${i + 2}")
        }
    }

    @Test
    fun aLongNoteWrapsInsideItsColumnAndTheRowIsNotSplit() {
        val note = (1..100).joinToString(" ") { "word" } // 499 characters
        val doc = paginator.paginate(content((1..40).map { row(it, note) }))
        val noteX = columnX[8]
        val noteRight = noteX + ReportLayout.COLUMN_WIDTHS[8]
        doc.pages.forEachIndexed { index, page ->
            val noteLines = page.texts().filter { it.style == ReportTextStyle.TABLE && it.x == noteX + ReportLayout.CELL_PADDING }
            noteLines.forEach { line ->
                val right = line.x + measurer.width(line.text, line.style)
                assertTrue(right <= noteRight - ReportLayout.CELL_PADDING + 0.01f, "Line too wide on page ${index + 1}: '${line.text}'")
            }
        }
        // 6 words of "word " fit a line (29 of 30 characters), so each note takes 17 lines, all on
        // the page of the row's first cell.
        doc.pages.drop(1).forEach { page ->
            val rows = page.texts().count { it.text.startsWith("row-") }
            val lines = page.texts().count { it.style == ReportTextStyle.TABLE && it.x == noteX + ReportLayout.CELL_PADDING }
            assertEquals(rows * 17, lines, "A note was split")
        }
    }

    @Test
    fun aWordLongerThanItsColumnIsBroken() {
        val doc = paginator.paginate(content(listOf(row(1, "x".repeat(200)))))
        val noteLines = doc.pages[1].texts().filter { it.text.startsWith("xxx") }
        assertEquals("x".repeat(200), noteLines.joinToString("") { it.text })
        assertTrue(noteLines.size > 1)
    }

    @Test
    fun aNoteKeepsItsLineBreaks() {
        val doc = paginator.paginate(content(listOf(row(1, "first\nsecond"))))
        val texts = doc.pages[1].texts().map { it.text }
        assertTrue("first" in texts && "second" in texts)
    }

    @Test
    fun nothingIsOutsideTheMargins() {
        val doc = paginator.paginate(content((1..200).map { row(it, "a note that is fairly long and wraps over a few lines") }))
        val left = ReportLayout.MARGIN
        val right = ReportLayout.PAGE_WIDTH - ReportLayout.MARGIN
        val bottom = ReportLayout.PAGE_HEIGHT - ReportLayout.MARGIN
        doc.pages.forEachIndexed { index, page ->
            page.items.forEach { item ->
                when (item) {
                    is ReportItem.Text -> {
                        assertTrue(item.x >= left && item.x + measurer.width(item.text, item.style) <= right + 0.01f, "x out of bounds on page ${index + 1}: $item")
                        assertTrue(item.top >= left && item.top + item.style.lineHeight <= bottom + 0.01f, "y out of bounds on page ${index + 1}: $item")
                    }
                    is ReportItem.Rule -> {
                        assertTrue(minOf(item.x1, item.x2) >= left - 0.01f && maxOf(item.x1, item.x2) <= right + 0.01f)
                        assertTrue(minOf(item.y1, item.y2) >= left - 0.01f && maxOf(item.y1, item.y2) <= bottom + 0.01f)
                    }
                    else -> Unit // charts, legends and bars: chartsLegendsAndBarsStayInsideTheMargins
                }
            }
        }
    }

    // User story 2: page 1 (contracts/pdf-report.md "Page 1"; research D9).

    @Test
    fun pageOneHasSummaryChartsAndCategoriesInOrder() {
        val doc = paginator.paginate(
            content(
                listOf(row(1)),
                summaryLines = listOf("2 readings", "Average 125/83 mmHg"),
                chartSections = listOf(bpSection, emptyPulse),
                categories = categories,
            ),
        )
        val page = doc.pages[0]
        val order = page.items.mapNotNull {
            when (it) {
                is ReportItem.Text -> it.text
                is ReportItem.Chart -> "<chart>"
                is ReportItem.Bar -> "<bar>"
                else -> null
            }
        }
        val expected = listOf(
            labels.title, "1 Nov 2026 – 30 Nov 2026", "Created on 6 Dec 2026, 11:00", "2 readings", "Average 125/83 mmHg",
            "Blood pressure", "<chart>", "Systolic", "Diastolic", "ESH thresholds 140/90", "Each point is a daily average.",
            "Pulse", "No readings with a pulse in this period.",
            "Categories", "Optimal", "10", "<bar>", "Grade 1 hypertension", "5", "<bar>",
        )
        assertEquals(expected, order.take(expected.size))
        // Then the ESH note and disclaimer, wrapped.
        assertTrue(order.drop(expected.size).joinToString(" ").contains("2023 ESH guideline"))
        assertEquals(3, page.items.filterIsInstance<ReportItem.LegendSample>().size)
        assertTrue(doc.pages[1].texts().any { it.text == "Readings" })
    }

    @Test
    fun categoryBarsAreProportionalToTheLargestCount() {
        val doc = paginator.paginate(content(listOf(row(1)), categories = categories))
        val bars = doc.pages[0].items.filterIsInstance<ReportItem.Bar>()
        assertEquals(2, bars.size)
        assertEquals(bars[0].width / 2, bars[1].width, 0.01f)
    }

    @Test
    fun aLongSummaryContinuesOnTheNextPageBeforeTheTable() {
        val doc = paginator.paginate(
            content(
                listOf(row(1)),
                summaryLines = (1..30).map { "Summary line $it" },
                chartSections = listOf(bpSection, bpSection.copy(title = "Pulse")),
                categories = categories,
            ),
        )
        val pageOf = { text: String -> doc.pages.indexOfFirst { p -> p.texts().any { it.text == text } } }
        assertEquals(0, pageOf("Summary line 30"))
        assertTrue(pageOf("Categories") >= 1, "Categories should move to page 2")
        assertTrue(pageOf("Readings") > pageOf("Categories"), "The table starts after the summary pages")
        // A chart is never split: it lies within one page.
        doc.pages.forEach { p ->
            p.items.filterIsInstance<ReportItem.Chart>().forEach {
                assertTrue(it.top + it.height <= ReportPaginator.BOTTOM + 0.01f)
            }
        }
    }

    @Test
    fun chartsLegendsAndBarsStayInsideTheMargins() {
        val doc = paginator.paginate(content(listOf(row(1)), chartSections = listOf(bpSection, bpSection), categories = categories))
        val right = ReportLayout.PAGE_WIDTH - ReportLayout.MARGIN
        doc.pages.flatMap { it.items }.forEach { item ->
            val (x, top, w, h) = when (item) {
                is ReportItem.Chart -> listOf(item.x, item.top, item.width, item.height)
                is ReportItem.LegendSample -> listOf(item.x, item.top, item.width, item.height)
                is ReportItem.Bar -> listOf(item.x, item.top, item.width, item.height)
                else -> return@forEach
            }
            assertTrue(x >= ReportLayout.MARGIN && x + w <= right + 0.01f, "x out of bounds: $item")
            assertTrue(top >= ReportLayout.MARGIN && top + h <= ReportPaginator.BOTTOM + 0.01f, "y out of bounds: $item")
        }
    }

    // User story 3: every page can be read on its own (FR-014, FR-015, SC-005; research D9).

    @Test
    fun everyPageHasTheTitlePeriodAndPageNOfM() {
        val doc = paginator.paginate(content((1..200).map { row(it) }, chartSections = listOf(bpSection, emptyPulse), categories = categories))
        val total = doc.pages.size
        assertTrue(total > 3)
        doc.pages.forEachIndexed { i, page ->
            val footer = page.footer()
            assertEquals(
                listOf("${labels.title} · 1 Nov 2026 – 30 Nov 2026", "Page ${i + 1} of $total"),
                footer.map { it.text },
                "Footer of page ${i + 1}",
            )
            val pageNumber = footer[1]
            val right = pageNumber.x + measurer.width(pageNumber.text, pageNumber.style)
            assertEquals(ReportLayout.PAGE_WIDTH - ReportLayout.MARGIN, right, 0.01f, "Page number is right-aligned")
            assertEquals(ReportLayout.PAGE_HEIGHT - ReportLayout.MARGIN - ReportTextStyle.FOOTER.lineHeight, pageNumber.top, 0.01f)
        }
    }

    @Test
    fun theFooterIsBelowEverythingElse() {
        val doc = paginator.paginate(content((1..300).map { row(it, "a note that wraps over a couple of lines in the note column") }))
        doc.pages.forEach { page ->
            val footerTop = page.footer().minOf { it.top }
            val lowest = page.texts().maxOf { it.top + it.style.lineHeight }
            assertTrue(lowest <= footerTop, "Content runs into the footer")
        }
    }

    @Test
    fun nothingIsOutsideTheMarginsForAnyNumberOfRows() {
        val longNote = (1..100).joinToString(" ") { "word" }
        for (rows in listOf(1, 45, 46, 1000)) {
            val doc = paginator.paginate(content((1..rows).map { row(it, if (it % 7 == 0) longNote else "") }))
            doc.pages.forEachIndexed { index, page ->
                page.items.filterIsInstance<ReportItem.Text>().forEach { t ->
                    assertTrue(t.x >= ReportLayout.MARGIN && t.x + measurer.width(t.text, t.style) <= ReportLayout.PAGE_WIDTH - ReportLayout.MARGIN + 0.01f, "$rows rows, page ${index + 1}: $t")
                    assertTrue(t.top >= ReportLayout.MARGIN && t.top + t.style.lineHeight <= ReportLayout.PAGE_HEIGHT - ReportLayout.MARGIN + 0.01f, "$rows rows, page ${index + 1}: $t")
                }
            }
            assertEquals((1..rows).map { "row-$it" }, doc.rowStarts().map { it.second.text })
        }
    }
}
