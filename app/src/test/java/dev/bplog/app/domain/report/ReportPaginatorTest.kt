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

    private fun content(rows: List<ReportRow>) = ReportContent(
        title = labels.title,
        periodText = "1 Nov 2026 – 30 Nov 2026",
        createdText = "Created on 6 Dec 2026, 11:00",
        summaryLines = listOf(labels.readingCount(rows.size)),
        tableHeading = labels.tableHeading,
        columns = labels.columns,
        rows = rows,
        totalCount = rows.size,
    )

    private fun ReportPage.texts() = items.filterIsInstance<ReportItem.Text>()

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
                }
            }
        }
    }
}
