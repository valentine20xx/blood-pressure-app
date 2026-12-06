package dev.bplog.app.domain.report

import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.ExportRequest
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.util.Result
import dev.bplog.app.fakes.testReportLabels
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * specs/004-pdf-report contracts/domain-api.md "ReportBuilder", user story 1: range, rows and
 * counts (data-model.md ReportRow, ReportContent.rows, ReportContent.totalCount,
 * ReportRequest.range).
 */
class ReportBuilderTest {

    private val berlin = ZoneId.of("Europe/Berlin")
    private val labels = testReportLabels()
    private var nextId = 1L

    private fun reading(
        at: String,
        systolic: Int? = 120,
        diastolic: Int? = 80,
        pulse: Int? = null,
        zone: ZoneId = berlin,
        arm: Arm? = null,
        position: Position? = null,
        note: String? = null,
        photo: Boolean = false,
        id: Long = nextId++,
    ) = Reading(
        id = id, systolic = systolic, diastolic = diastolic, pulse = pulse,
        measuredAt = Instant.parse(at), zoneId = zone, arm = arm, position = position, note = note,
        createdAt = Instant.parse(at), updatedAt = Instant.parse(at),
        photo = if (photo) PhotoRef("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg") else null,
    )

    private fun request(
        from: LocalDate = LocalDate.of(2026, 11, 1),
        to: LocalDate = LocalDate.of(2026, 11, 30),
        locale: Locale = Locale.GERMANY,
    ) = ReportRequest(ExportRequest(from, to), Instant.parse("2026-12-06T10:00:00Z"), berlin, locale)

    private fun build(readings: List<Reading>, request: ReportRequest = request()): ReportContent {
        val result = ReportBuilder.build(readings, request, labels)
        assertIs<Result.Success<ReportContent>>(result)
        return result.data
    }

    @Test
    fun readingsOutsideTheRangeAreLeftOut() {
        val inside = reading("2026-11-10T08:00:00Z")
        val before = reading("2026-10-31T08:00:00Z")
        val after = reading("2026-12-01T08:00:00Z")
        val content = build(listOf(before, inside, after))
        assertEquals(listOf(inside.id), content.rows.map { it.readingId })
        assertEquals(1, content.totalCount)
    }

    @Test
    fun aReadingIsJudgedByItsDateInItsOwnZone() {
        // 23:30 on 30 Nov in Lisbon is already 1 Dec in Berlin; it belongs to 30 Nov.
        val lisbon = reading("2026-11-30T23:30:00Z", zone = ZoneId.of("Europe/Lisbon"))
        assertEquals(listOf(lisbon.id), build(listOf(lisbon)).rows.map { it.readingId })
    }

    @Test
    fun anEmptyRangeIsNothingToReport() {
        val result = ReportBuilder.build(listOf(reading("2026-10-01T08:00:00Z")), request(), labels)
        assertEquals(Result.Error(ReportError.NOTHING_TO_REPORT), result)
    }

    @Test
    fun fromAfterToIsAnInvalidRange() {
        val result = ReportBuilder.build(
            listOf(reading("2026-11-10T08:00:00Z")),
            request(from = LocalDate.of(2026, 11, 30), to = LocalDate.of(2026, 11, 1)),
            labels,
        )
        assertEquals(Result.Error(ReportError.INVALID_RANGE), result)
    }

    @Test
    fun rowsAreNewestFirstWithTiesByIdDescending() {
        val old = reading("2026-11-02T08:00:00Z", id = 5)
        val sameA = reading("2026-11-20T08:00:00Z", id = 7)
        val sameB = reading("2026-11-20T08:00:00Z", id = 9)
        val content = build(listOf(sameA, old, sameB))
        assertEquals(listOf(9L, 7L, 5L), content.rows.map { it.readingId })
    }

    @Test
    fun aFullReadingShowsEveryValueExactlyAsStored() {
        val r = reading(
            "2026-11-10T08:05:00Z", systolic = 141, diastolic = 91, pulse = 72,
            arm = Arm.LEFT, position = Position.SITTING, note = "after coffee, = 2 cups", photo = true,
        )
        assertEquals(
            listOf("10.11.26, 09:05", "141", "91", "72", "Grade 1 hypertension", "Left", "Sitting", "Yes", "after coffee, = 2 cups"),
            build(listOf(r)).rows.single().cells,
        )
    }

    @Test
    fun missingValuesAreEmptyCellsNeverZero() {
        val r = reading("2026-11-10T08:05:00Z", systolic = null, diastolic = null, photo = true)
        assertEquals(
            listOf("10.11.26, 09:05", "", "", "", "", "", "", "Yes", ""),
            build(listOf(r)).rows.single().cells,
        )
    }

    @Test
    fun isolatedSystolicGetsItsFullLabel() {
        val r = reading("2026-11-10T08:05:00Z", systolic = 165, diastolic = 85)
        assertEquals("Isolated systolic hypertension, grade 2", build(listOf(r)).rows.single().cells[4])
    }

    @Test
    fun headerTextsUseTheLabelsAndTheLocale() {
        val content = build(listOf(reading("2026-11-10T08:05:00Z"), reading("2026-11-11T08:05:00Z", systolic = null, diastolic = null, photo = true)))
        assertEquals("Blood pressure report", content.title)
        assertEquals("01.11.2026 – 30.11.2026", content.periodText)
        assertEquals("Created on 06.12.2026, 11:00", content.createdText)
        assertEquals("2 readings", content.summaryLines.first())
        assertEquals(2, content.totalCount)
        assertEquals(labels.columns, content.columns)
        assertEquals("Readings", content.tableHeading)
    }

    @Test
    fun fileNameHasTheRange() {
        assertEquals(
            "bp-log-report_2026-11-01_2026-11-30.pdf",
            ReportLayout.fileName(ExportRequest(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))),
        )
    }

    // User story 2: summary, charts and categories (data-model.md ReportContent.summary,
    // ReportContent.leftOutCount, ReportContent.bpChart, ReportContent.pulseChart,
    // ReportContent.categories).

    @Test
    fun averagesMatchTheSummaryScreenCalculation() {
        val readings = listOf(
            reading("2026-11-10T08:00:00Z", 120, 80, pulse = 60),
            reading("2026-11-11T08:00:00Z", 130, 85),
            reading("2026-11-12T08:00:00Z", 140, 90, pulse = 71),
        )
        val content = build(readings)
        val summary = dev.bplog.app.domain.ReadingStats.summarize(readings)
        assertEquals(
            listOf("3 readings", "Average 130/85 mmHg", "Average pulse 66 bpm", "Systolic 120–140 · diastolic 80–90 mmHg"),
            content.summaryLines,
        )
        assertEquals(130, summary.avgSystolic)
        assertEquals(66, summary.avgPulse)
    }

    @Test
    fun photoOnlyReadingsAreCountedAsLeftOut() {
        val content = build(
            listOf(
                reading("2026-11-10T08:00:00Z", 120, 80),
                reading("2026-11-11T08:00:00Z", 140, 90),
                reading("2026-11-12T08:00:00Z", null, null, photo = true),
            ),
        )
        assertEquals(1, content.leftOutCount)
        assertEquals(3, content.totalCount)
        assertEquals(3, content.rows.size)
        assertEquals(
            "1 readings without blood pressure values are listed in the table but not used in averages, charts or categories.",
            content.summaryLines[1],
        )
        assertEquals("Average 130/85 mmHg", content.summaryLines[2])
        assertEquals(2, content.chartSections[0].chart!!.series.first().points.size)
    }

    @Test
    fun noLeftOutSentenceWhenEveryReadingHasValues() {
        val content = build(listOf(reading("2026-11-10T08:00:00Z"), reading("2026-11-11T08:00:00Z")))
        assertEquals(0, content.leftOutCount)
        assertTrue(content.summaryLines.none { "without blood pressure values" in it })
    }

    @Test
    fun onlyPhotoReadingsGiveNoAveragesAndNoCategories() {
        val content = build(listOf(reading("2026-11-10T08:00:00Z", null, null, photo = true)))
        assertEquals(listOf("1 reading", content.summaryLines[1]), content.summaryLines)
        assertEquals(emptyList(), content.categories)
        assertNull(content.chartSections[0].chart)
    }

    @Test
    fun categoriesAreInSeverityOrderWithTheirLabelsAndTheEshNote() {
        val content = build(
            listOf(
                reading("2026-11-10T08:00:00Z", 165, 85),
                reading("2026-11-11T08:00:00Z", 118, 78),
                reading("2026-11-12T08:00:00Z", 142, 92),
                reading("2026-11-13T08:00:00Z", 115, 75),
            ),
        )
        assertEquals(
            listOf(
                ReportCategoryLine("Optimal", 2),
                ReportCategoryLine("Grade 1 hypertension", 1),
                ReportCategoryLine("Isolated systolic hypertension, grade 2", 1),
            ),
            content.categories,
        )
        assertEquals("Categories", content.categoriesHeading)
        assertTrue("2023 ESH" in content.categoryNote && "not a diagnosis" in content.categoryNote)
    }

    @Test
    fun chartSectionsHaveTitlesLegendsAndUnits() {
        val content = build(
            listOf(reading("2026-11-10T08:00:00Z", pulse = 60), reading("2026-11-11T08:00:00Z", pulse = 70)),
        )
        val (bp, pulse) = content.chartSections
        assertEquals("Blood pressure", bp.title)
        assertEquals("mmHg", bp.chart!!.unit)
        assertEquals(
            listOf(
                ReportLegendItem("Systolic", ChartSeriesKind.SYSTOLIC),
                ReportLegendItem("Diastolic", ChartSeriesKind.DIASTOLIC),
                ReportLegendItem("ESH thresholds 140/90", ChartSeriesKind.THRESHOLD),
            ),
            bp.legend,
        )
        assertNull(bp.caption)
        assertEquals("Pulse", pulse.title)
        assertEquals("bpm", pulse.chart!!.unit)
        assertEquals(listOf(ReportLegendItem("Pulse", ChartSeriesKind.PULSE)), pulse.legend)
    }

    @Test
    fun withoutEnoughDataTheChartsAreReplacedByText() {
        val content = build(listOf(reading("2026-11-10T08:00:00Z")))
        val (bp, pulse) = content.chartSections
        assertNull(bp.chart)
        assertEquals("Not enough data for a trend. At least 2 readings with values are needed.", bp.emptyText)
        assertNull(pulse.chart)
        assertEquals("No readings with a pulse in this period.", pulse.emptyText)
    }

    @Test
    fun oneReadingWithAPulseIsNotEnoughForAPulseTrend() {
        val content = build(listOf(reading("2026-11-10T08:00:00Z", pulse = 60), reading("2026-11-11T08:00:00Z")))
        assertNull(content.chartSections[1].chart)
        assertEquals("Not enough data for a trend. At least 2 readings with values are needed.", content.chartSections[1].emptyText)
    }

    @Test
    fun averagedChartsSaySo() {
        val readings = (0 until 202).map { i -> reading("2026-11-%02dT0%d:00:00Z".format(1 + i % 28, i % 3)) }
        val content = build(readings)
        assertEquals(ChartBucket.DAY, content.chartSections[0].chart!!.bucket)
        assertEquals("Each point is a daily average.", content.chartSections[0].caption)
    }

    // User story 3: times in their own zone, the offset when it differs, the phone's formats
    // (FR-018; data-model.md ReportRequest.zone, ReportRequest.locale).

    @Test
    fun aReadingFromAnotherOffsetShowsIt() {
        val london = reading("2026-07-10T08:05:00Z", zone = ZoneId.of("Europe/London")) // +01:00, phone +02:00
        val paris = reading("2026-07-11T08:05:00Z", zone = ZoneId.of("Europe/Paris")) // same offset as Berlin
        val rows = build(listOf(london, paris), request(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31))).rows
        assertEquals("11.07.26, 10:05", rows[0].cells[0])
        assertEquals("10.07.26, 09:05 (UTC+01:00)", rows[1].cells[0])
    }

    @Test
    fun theOffsetRuleFollowsDaylightSavingTime() {
        // Lagos is always +01:00: the same as Berlin in winter, an hour behind in summer.
        val lagos = ZoneId.of("Africa/Lagos")
        val winter = reading("2026-01-15T08:00:00Z", zone = lagos)
        val summer = reading("2026-07-15T08:00:00Z", zone = lagos)
        val rows = build(listOf(winter, summer), request(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))).rows
        assertEquals("15.07.26, 09:00 (UTC+01:00)", rows[0].cells[0])
        assertEquals("15.01.26, 09:00", rows[1].cells[0])
    }

    @Test
    fun utcIsWrittenAsPlusZero() {
        val utc = reading("2026-11-10T08:05:00Z", zone = ZoneId.of("UTC"))
        assertEquals("10.11.26, 08:05 (UTC+00:00)", build(listOf(utc)).rows.single().cells[0])
    }

    @Test
    fun datesFollowThePhonesLocale() {
        val r = reading("2026-11-10T08:05:00Z")
        val us = build(listOf(r), request(locale = Locale.US))
        assertTrue(us.rows.single().cells[0].matches(Regex("11/10/26, 9:05[ \\u202F]AM")), us.rows.single().cells[0])
        assertEquals("Nov 1, 2026 – Nov 30, 2026", us.periodText)

        val ru = build(listOf(r), request(locale = Locale.forLanguageTag("ru")))
        assertEquals("10.11.2026, 09:05", ru.rows.single().cells[0])

        val de = build(listOf(r), request(locale = Locale.GERMANY))
        assertEquals("10.11.26, 09:05", de.rows.single().cells[0])
        assertEquals("Created on 06.12.2026, 11:00", de.createdText)
    }

    @Test
    fun thePageLabelComesFromTheLabels() {
        assertEquals("Page 2 of 5", build(listOf(reading("2026-11-10T08:05:00Z"))).pageOf(2, 5))
    }
}
