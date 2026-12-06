package dev.bplog.app

import android.net.Uri
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.bplog.app.debug.DebugTools
import dev.bplog.app.domain.model.ExportRequest
import dev.bplog.app.domain.report.ReportBuilder
import dev.bplog.app.domain.report.ReportContent
import dev.bplog.app.domain.report.ReportRequest
import dev.bplog.app.domain.util.Result
import dev.bplog.app.ui.report.reportLabels
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * specs/004-pdf-report SC-002: a report of 1,000 readings is ready within 10 s and one of
 * 10,000 within 60 s, from reading the database to the finished file, with the app's real
 * data source, builder and exporter.
 */
@RunWith(AndroidJUnit4::class)
class ReportPerformanceTest {

    private val app get() = ApplicationProvider.getApplicationContext<BpLogApplication>()
    private val container get() = app.container
    private val file by lazy { File(app.cacheDir, "report-performance-test.pdf") }

    @Before
    fun clearBefore() = container.database.clearAllTables()

    @After
    fun clear() {
        container.database.clearAllTables()
        file.delete()
    }

    /** Time to read all readings, build the content and write the PDF, in milliseconds. */
    private fun reportMillis(expectedReadings: Int): Long = runBlocking {
        val today = container.clock().atZone(container.zone()).toLocalDate()
        val range = ExportRequest(LocalDate.of(1990, 1, 1), today)
        val started = SystemClock.elapsedRealtime()
        val readings = assertIs<Result.Success<List<dev.bplog.app.domain.model.Reading>>>(container.readingDataSource.readingsForExport(range)).data
        val request = ReportRequest(range, container.clock(), container.zone(), Locale.UK)
        val content = assertIs<Result.Success<ReportContent>>(ReportBuilder.build(readings, request, reportLabels(app))).data
        val result = container.reportExporter.save(Uri.fromFile(file).toString(), content) { _, _ -> }
        val elapsed = SystemClock.elapsedRealtime() - started
        assertEquals(Result.Success(Unit), result)
        assertEquals(expectedReadings, content.totalCount)
        assertTrue(file.length() > 0)
        elapsed
    }

    @Test
    fun oneThousandReadingsWithin10Seconds() {
        runBlocking { DebugTools.seed(container, count = 1_000, spanDays = 365) }
        val ms = reportMillis(1_000)
        assertTrue(ms <= 10_000, "report of 1,000 readings took $ms ms")
    }

    @Test
    fun tenThousandReadingsWithin60Seconds() {
        runBlocking { DebugTools.seed(container, count = 10_000, spanDays = 5_000) }
        val ms = reportMillis(10_000)
        assertTrue(ms <= 60_000, "report of 10,000 readings took $ms ms")
    }
}
