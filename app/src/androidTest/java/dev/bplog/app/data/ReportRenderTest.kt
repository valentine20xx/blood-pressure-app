package dev.bplog.app.data

import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.data.report.AndroidReportExporter
import dev.bplog.app.data.report.PdfReportRenderer
import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.ExportRequest
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.report.ReportBuilder
import dev.bplog.app.domain.report.ReportContent
import dev.bplog.app.domain.report.ReportPaginator
import dev.bplog.app.domain.report.ReportRequest
import dev.bplog.app.domain.util.Result
import dev.bplog.app.ui.report.reportLabels
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * specs/004-pdf-report: a real PDF written by the exporter and read back with [PdfRenderer]
 * (quickstart.md "Automated checks", SC-003, FR-006, FR-017).
 */
@RunWith(AndroidJUnit4::class)
class ReportRenderTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val exporter = AndroidReportExporter(context)
    private val out = File(context.cacheDir, "report-render-test.pdf")
    private val zone = ZoneId.of("Europe/Berlin")

    @Before
    fun setUp() {
        out.delete()
    }

    @After
    fun tearDown() {
        out.delete()
        runBlocking { exporter.cleanOld() }
    }

    private fun readings(count: Int): List<Reading> {
        val start = Instant.parse("2026-11-01T06:00:00Z")
        return (1..count).map { i ->
            val at = start.plusSeconds(i * 600L)
            Reading(
                id = i.toLong(), systolic = 100 + i % 90, diastolic = 60 + i % 30, pulse = if (i % 3 == 0) null else 50 + i % 40,
                measuredAt = at, zoneId = zone, arm = if (i % 2 == 0) Arm.LEFT else null,
                position = Position.SITTING, note = "note-$i", createdAt = at, updatedAt = at,
            )
        }
    }

    private fun content(readings: List<Reading>): ReportContent {
        val request = ReportRequest(
            ExportRequest(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 31)),
            Instant.parse("2026-12-06T10:00:00Z"), zone, Locale.UK,
        )
        val result = ReportBuilder.build(readings, request, reportLabels(context))
        assertIs<Result.Success<ReportContent>>(result)
        return result.data
    }

    private fun <T> openPdf(block: (PdfRenderer) -> T): T =
        ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use(block) }

    @Test
    fun pagesMatchTheLayoutAndFitA4AndLetter() = runBlocking {
        val content = content(readings(150))
        val expectedPages = ReportPaginator(PdfReportRenderer().measurer).paginate(content).pages.size
        val progress = mutableListOf<Int>()

        val result = exporter.save(Uri.fromFile(out).toString(), content) { page, of ->
            progress += page
            assertEquals(expectedPages, of)
        }

        assertEquals(Result.Success(Unit), result)
        assertEquals((1..expectedPages).toList(), progress)
        openPdf { pdf ->
            assertEquals(expectedPages, pdf.pageCount)
            for (i in 0 until pdf.pageCount) {
                pdf.openPage(i).use { page ->
                    assertEquals(595, page.width)
                    assertEquals(792, page.height)
                }
            }
        }
    }

    @Test
    fun everyReadingIsInThePageTextExactlyAsStored() = runBlocking {
        if (Build.VERSION.SDK_INT < 35) return@runBlocking // text extraction needs API 35
        val readings = readings(120)
        assertEquals(Result.Success(Unit), exporter.save(Uri.fromFile(out).toString(), content(readings)) { _, _ -> })

        val text = openPdf { pdf ->
            (0 until pdf.pageCount).joinToString("\n") { i ->
                pdf.openPage(i).use { page -> page.textContents.joinToString("\n") { it.text } }
            }
        }
        assertTrue("Blood pressure report" in text)
        assertTrue("120 readings" in text)
        val words = text.split(Regex("\\s+")).toSet()
        readings.forEach { r ->
            assertTrue("note-${r.id}" in words, "Missing note-${r.id}")
            assertTrue(r.systolic.toString() in words && r.diastolic.toString() in words)
        }
    }

    @Test
    fun pageOneHasTheSummaryChartsAndCategoriesAsText() = runBlocking {
        if (Build.VERSION.SDK_INT < 35) return@runBlocking // text extraction needs API 35
        val readings = readings(120)
        val content = content(readings)
        assertEquals(Result.Success(Unit), exporter.save(Uri.fromFile(out).toString(), content) { _, _ -> })

        val page1 = openPdf { pdf -> pdf.openPage(0).use { page -> page.textContents.joinToString("\n") { it.text } } }
        val summary = dev.bplog.app.domain.ReadingStats.summarize(readings)
        assertTrue("Average ${summary.avgSystolic}/${summary.avgDiastolic} mmHg" in page1, page1)
        assertTrue("Blood pressure" in page1 && "Pulse" in page1)
        assertTrue("ESH thresholds 140/90" in page1)
        content.categories.forEach { assertTrue(it.label in page1, "Missing category ${it.label}") }
        assertTrue("not a diagnosis" in page1.replace("\n", " "))
        val pages = openPdf { it.pageCount }
        assertTrue("Page 1 of $pages" in page1, "Footer missing on page 1")
    }

    @Test
    fun cancellingDeletesThePartialFile() = runBlocking {
        val content = content(readings(3000))
        lateinit var job: Job
        job = launch(Dispatchers.Default, start = CoroutineStart.LAZY) {
            exporter.save(Uri.fromFile(out).toString(), content) { page, _ -> if (page == 2) job.cancel() }
        }
        job.start()
        job.join()
        assertTrue(job.isCancelled)
        assertFalse(out.exists(), "The partial report must be deleted")
    }

    @Test
    fun shareFilesGoToTheReportFolderAndAreCleanedUp() = runBlocking {
        val result = exporter.createShareFile("bp-log-report_2026-11-01_2026-12-31.pdf", content(readings(5))) { _, _ -> }
        assertIs<Result.Success<String>>(result)
        assertTrue(result.data.startsWith("content://"))
        val file = File(File(context.cacheDir, "report"), "bp-log-report_2026-11-01_2026-12-31.pdf")
        assertTrue(file.length() > 0)

        exporter.cleanOld()
        assertFalse(file.exists())
    }
}
