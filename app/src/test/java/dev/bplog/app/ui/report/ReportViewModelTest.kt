package dev.bplog.app.ui.report

import dev.bplog.app.R
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.report.ReportError
import dev.bplog.app.fakes.FakeReadingLocalDataSource
import dev.bplog.app.fakes.FakeReportExporter
import dev.bplog.app.fakes.FixedClock
import dev.bplog.app.fakes.MainDispatcherRule
import dev.bplog.app.fakes.testReportLabels
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** specs/004-pdf-report user story 1, contracts/ui-navigation.md, data-model.md "Report screen state". */
class ReportViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val clock = FixedClock() // 2026-11-28T08:30:00Z, Europe/Berlin
    private val dataSource = FakeReadingLocalDataSource()
    private val exporter = FakeReportExporter()

    private fun viewModel() = ReportViewModel(
        dataSource, exporter, { testReportLabels() }, clock.clock, clock.zoneProvider, { Locale.UK },
    )

    private suspend fun seed(at: String, systolic: Int = 120, zone: String = "Europe/Berlin"): Reading = dataSource.seed(
        Reading(
            systolic = systolic, diastolic = 80, pulse = null, measuredAt = Instant.parse(at), zoneId = ZoneId.of(zone),
            arm = null, position = null, note = null, createdAt = Instant.parse(at), updatedAt = Instant.parse(at),
        ),
    )

    private suspend fun ReportViewModel.current(): ReportState = state.first { !it.isLoading }

    private fun ReportViewModel.range(from: LocalDate, to: LocalDate) {
        onAction(ReportAction.OnFromPicked(from))
        onAction(ReportAction.OnToPicked(to))
    }

    @Test
    fun rangeIsPresetToAllReadings() = runTest {
        seed("2026-11-27T08:00:00Z")
        // 23:30 UTC on 2 Mar is 3 Mar in Berlin but 2 Mar in Lisbon, the reading's own zone.
        seed("2026-03-02T23:30:00Z", zone = "Europe/Lisbon")
        val s = viewModel().current()
        assertEquals(LocalDate.of(2026, 3, 2), s.from)
        assertEquals(LocalDate.of(2026, 11, 28), s.to)
        assertEquals(2, s.readingCount)
        assertEquals("bp-log-report_2026-03-02_2026-11-28.pdf", s.fileName)
        assertTrue(s.canCreate)
    }

    @Test
    fun withoutReadingsTheRangeIsTodayAndNothingCanBeCreated() = runTest {
        val s = viewModel().current()
        assertEquals(LocalDate.of(2026, 11, 28), s.from)
        assertEquals(0, s.readingCount)
        assertFalse(s.canCreate)
    }

    @Test
    fun oldReportsAreCleanedWhenTheScreenOpens() {
        viewModel()
        assertEquals(1, exporter.cleanCalls)
    }

    @Test
    fun countFollowsTheRange() = runTest {
        seed("2026-11-27T08:00:00Z")
        seed("2026-09-01T08:00:00Z")
        val vm = viewModel()
        vm.range(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 28))
        assertEquals(1, vm.current().readingCount)
    }

    @Test
    fun addedReadingsUpdateTheCountButNotTheChosenDates() = runTest {
        seed("2026-11-20T08:00:00Z")
        val vm = viewModel()
        seed("2026-11-25T08:00:00Z")
        val s = vm.current()
        assertEquals(2, s.readingCount)
        assertEquals(LocalDate.of(2026, 11, 20), s.from)
    }

    @Test
    fun anInvalidRangeShowsAnErrorAndCreatesNothing() = runTest {
        seed("2026-11-27T08:00:00Z")
        val vm = viewModel()
        vm.range(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 10))
        val s = vm.current()
        assertNotNull(s.rangeError)
        assertFalse(s.canCreate)

        vm.onAction(ReportAction.OnShareClick)
        assertEquals(ReportEvent.ShowMessage(UiText.StringResource(R.string.export_invalid_range)), vm.events.first())
        assertTrue(exporter.shareFiles.isEmpty())
    }

    @Test
    fun anEmptyRangeSaysNothingToReport() = runTest {
        seed("2026-08-01T08:00:00Z")
        val vm = viewModel()
        vm.range(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 28))
        assertFalse(vm.current().canCreate)

        vm.onAction(ReportAction.OnSaveClick)
        assertEquals(ReportEvent.ShowMessage(UiText.StringResource(R.string.report_nothing)), vm.events.first())
        vm.onAction(ReportAction.OnShareClick)
        assertEquals(ReportEvent.ShowMessage(UiText.StringResource(R.string.report_nothing)), vm.events.first())
        assertTrue(exporter.saved.isEmpty() && exporter.shareFiles.isEmpty())
    }

    @Test
    fun saveAsksForALocationThenWritesThere() = runTest {
        val r = seed("2026-11-27T08:00:00Z")
        val vm = viewModel()

        vm.onAction(ReportAction.OnSaveClick)
        assertEquals(ReportEvent.ChooseSaveLocation("bp-log-report_2026-11-27_2026-11-28.pdf"), vm.events.first())

        vm.onAction(ReportAction.OnSaveLocationChosen("content://docs/report.pdf"))
        assertEquals(ReportEvent.ShowMessage(UiText.StringResource(R.string.report_saved)), vm.events.first())
        val content = exporter.saved.getValue("content://docs/report.pdf")
        assertEquals(listOf(r.id), content.rows.map { it.readingId })
        assertNull(vm.current().progress)
    }

    @Test
    fun cancellingTheSaveLocationWritesNothing() = runTest {
        seed("2026-11-27T08:00:00Z")
        val vm = viewModel()
        vm.onAction(ReportAction.OnSaveClick)
        vm.events.first()
        vm.onAction(ReportAction.OnSaveLocationChosen(null))
        assertTrue(exporter.saved.isEmpty())
        assertNull(vm.current().progress)
    }

    @Test
    fun shareWritesTheReportAndOpensTheShareSheet() = runTest {
        seed("2026-11-27T08:00:00Z")
        val vm = viewModel()
        vm.onAction(ReportAction.OnShareClick)
        assertEquals(ReportEvent.Share("content://test/report/bp-log-report_2026-11-27_2026-11-28.pdf"), vm.events.first())
        assertEquals(1, exporter.shareFiles.size)
    }

    @Test
    fun progressCountsPages() = runTest {
        seed("2026-11-27T08:00:00Z")
        val vm = viewModel()
        val seen = mutableListOf<ReportProgress?>()
        exporter.afterProgress = { _, _ -> seen += vm.state.value.progress }
        vm.onAction(ReportAction.OnShareClick)
        vm.events.first()
        assertEquals(listOf<ReportProgress?>(ReportProgress(1, 3), ReportProgress(2, 3), ReportProgress(3, 3)), seen)
        assertNull(vm.current().progress)
    }

    @Test
    fun theButtonsAreOffWhileWritingAndASecondClickDoesNothing() = runTest {
        seed("2026-11-27T08:00:00Z")
        val gate = CompletableDeferred<Unit>()
        exporter.gate = gate
        val vm = viewModel()
        vm.onAction(ReportAction.OnShareClick)
        assertNotNull(vm.current().progress)
        assertFalse(vm.current().canCreate)

        vm.onAction(ReportAction.OnShareClick)
        gate.complete(Unit)
        vm.events.first()
        assertEquals(1, exporter.shareFiles.size)
    }

    @Test
    fun cancelStopsWritingAndDeletesThePartialDocument() = runTest {
        seed("2026-11-27T08:00:00Z")
        exporter.gate = CompletableDeferred()
        val vm = viewModel()
        vm.onAction(ReportAction.OnSaveClick)
        vm.events.first()
        vm.onAction(ReportAction.OnSaveLocationChosen("content://docs/report.pdf"))
        assertNotNull(vm.current().progress)

        vm.onAction(ReportAction.OnCancelClick)
        assertNull(vm.current().progress)
        assertEquals(listOf("content://docs/report.pdf"), exporter.deleted)
        assertTrue(exporter.saved.isEmpty())
    }

    @Test
    fun errorsAreShown() = runTest {
        seed("2026-11-27T08:00:00Z")
        exporter.error = ReportError.DISK_FULL
        val vm = viewModel()
        vm.onAction(ReportAction.OnShareClick)
        assertEquals(ReportEvent.ShowMessage(UiText.StringResource(R.string.error_disk_full)), vm.events.first())
        exporter.error = ReportError.UNKNOWN
        vm.onAction(ReportAction.OnShareClick)
        assertEquals(ReportEvent.ShowMessage(UiText.StringResource(R.string.report_error_unknown)), vm.events.first())
    }

    @Test
    fun pickersOpenAndClose() = runTest {
        val vm = viewModel()
        vm.onAction(ReportAction.OnFromClick)
        assertTrue(vm.current().showFromPicker)
        vm.onAction(ReportAction.OnFromPicked(LocalDate.of(2026, 11, 1)))
        assertFalse(vm.current().showFromPicker)
        vm.onAction(ReportAction.OnToClick)
        assertTrue(vm.current().showToPicker)
        vm.onAction(ReportAction.OnPickerDismiss)
        assertFalse(vm.current().showToPicker)
    }
}
