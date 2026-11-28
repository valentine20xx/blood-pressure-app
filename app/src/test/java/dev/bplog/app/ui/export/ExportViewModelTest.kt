package dev.bplog.app.ui.export

import dev.bplog.app.R
import dev.bplog.app.domain.CsvFormatter
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.fakes.FakeExportFileStore
import dev.bplog.app.fakes.FakeReadingLocalDataSource
import dev.bplog.app.fakes.FixedClock
import dev.bplog.app.fakes.MainDispatcherRule
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** User story 4 (spec FR-016, FR-017; data-model.md "ExportRequest"). */
class ExportViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val clock = FixedClock() // 2026-11-28T08:30:00Z, Europe/Berlin
    private val dataSource = FakeReadingLocalDataSource()
    private val store = FakeExportFileStore()

    private fun viewModel() = ExportViewModel(dataSource, store, clock.clock, clock.zoneProvider)

    private suspend fun seed(at: String, systolic: Int = 120, zone: String = "Europe/Berlin"): Reading = dataSource.seed(
        Reading(
            systolic = systolic, diastolic = 80, pulse = null, measuredAt = Instant.parse(at), zoneId = ZoneId.of(zone),
            arm = null, position = null, note = null, createdAt = Instant.parse(at), updatedAt = Instant.parse(at),
        ),
    )

    private suspend fun ExportViewModel.current(): ExportState = state.first { !it.isLoading }

    private fun ExportViewModel.range(from: LocalDate, to: LocalDate) {
        onAction(ExportAction.OnFromPicked(from))
        onAction(ExportAction.OnToPicked(to))
    }

    @Test
    fun defaultRangeIsTheLast30Days() = runTest {
        val s = viewModel().current()
        assertEquals(LocalDate.of(2026, 10, 29), s.from)
        assertEquals(LocalDate.of(2026, 11, 28), s.to)
        assertEquals("bp-log_2026-10-29_2026-11-28.csv", s.fileName)
        assertNull(s.rangeError)
    }

    @Test
    fun oldExportFilesAreCleanedWhenTheScreenOpens() {
        viewModel()
        assertEquals(1, store.cleanCalls)
    }

    @Test
    fun readingCountFollowsTheRange() = runTest {
        seed("2026-11-27T08:00:00Z")
        seed("2026-11-01T08:00:00Z")
        seed("2026-09-01T08:00:00Z")
        val vm = viewModel()
        assertEquals(2, vm.current().readingCount)

        vm.range(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 11, 28))
        assertEquals(3, vm.current().readingCount)
    }

    @Test
    fun fromAfterToIsRejected() = runTest {
        seed("2026-11-27T08:00:00Z")
        val vm = viewModel()
        vm.range(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 10))
        assertNotNull(vm.current().rangeError)

        vm.onAction(ExportAction.OnShareClick)
        assertEquals(ExportEvent.ShowMessage(UiText.StringResource(R.string.export_invalid_range)), vm.events.first())
        vm.onAction(ExportAction.OnSaveClick)
        assertEquals(ExportEvent.ShowMessage(UiText.StringResource(R.string.export_invalid_range)), vm.events.first())
        assertTrue(store.shareFiles.isEmpty())
    }

    @Test
    fun emptyRangeSaysNothingToExportAndCreatesNoFile() = runTest {
        seed("2026-08-01T08:00:00Z")
        val vm = viewModel()

        vm.onAction(ExportAction.OnShareClick)
        assertEquals(ExportEvent.ShowMessage(UiText.StringResource(R.string.export_nothing)), vm.events.first())
        vm.onAction(ExportAction.OnSaveClick)
        assertEquals(ExportEvent.ShowMessage(UiText.StringResource(R.string.export_nothing)), vm.events.first())
        assertTrue(store.shareFiles.isEmpty())
        assertTrue(store.saved.isEmpty())
    }

    @Test
    fun readingIsMatchedByItsOwnLocalDate() = runTest {
        // 23:30 on Nov 20 in Lisbon is already Nov 21 in Berlin (the device zone).
        seed("2026-11-20T23:30:00Z", zone = "Europe/Lisbon")
        val vm = viewModel()

        vm.range(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 20))
        assertEquals(1, vm.current().readingCount)
        vm.onAction(ExportAction.OnShareClick)
        vm.events.first()
        assertEquals(1, store.shareFiles.size)

        vm.range(LocalDate.of(2026, 11, 21), LocalDate.of(2026, 11, 21))
        assertEquals(0, vm.current().readingCount)
    }

    @Test
    fun shareWritesTheCsvAndOpensTheShareSheet() = runTest {
        val inside = seed("2026-11-27T08:00:00Z", systolic = 131)
        seed("2026-09-01T08:00:00Z") // outside the default range
        val vm = viewModel()

        vm.onAction(ExportAction.OnShareClick)

        val event = vm.events.first()
        assertEquals(ExportEvent.Share("content://test/exports/bp-log_2026-10-29_2026-11-28.csv"), event)
        assertEquals(CsvFormatter.format(listOf(inside)), store.shareFiles["bp-log_2026-10-29_2026-11-28.csv"])
    }

    @Test
    fun saveAsksForALocationThenWritesThere() = runTest {
        val inside = seed("2026-11-27T08:00:00Z")
        val vm = viewModel()

        vm.onAction(ExportAction.OnSaveClick)
        assertEquals(ExportEvent.ChooseSaveLocation("bp-log_2026-10-29_2026-11-28.csv"), vm.events.first())

        vm.onAction(ExportAction.OnSaveLocationChosen("content://docs/picked.csv"))
        assertEquals(ExportEvent.ShowMessage(UiText.StringResource(R.string.export_saved)), vm.events.first())
        assertEquals(CsvFormatter.format(listOf(inside)), store.saved["content://docs/picked.csv"])
    }

    @Test
    fun cancellingTheSaveLocationWritesNothing() = runTest {
        seed("2026-11-27T08:00:00Z")
        val vm = viewModel()
        vm.onAction(ExportAction.OnSaveClick)
        vm.events.first()
        vm.onAction(ExportAction.OnSaveLocationChosen(null))
        assertTrue(store.saved.isEmpty())
    }

    @Test
    fun storageFailureIsShown() = runTest {
        seed("2026-11-27T08:00:00Z")
        store.error = DataError.Local.DISK_FULL
        val vm = viewModel()
        vm.onAction(ExportAction.OnShareClick)
        assertEquals(ExportEvent.ShowMessage(UiText.StringResource(R.string.error_disk_full)), vm.events.first())
    }

    @Test
    fun pickersOpenAndClose() = runTest {
        val vm = viewModel()
        vm.onAction(ExportAction.OnFromClick)
        assertTrue(vm.current().showFromPicker)
        vm.onAction(ExportAction.OnFromPicked(LocalDate.of(2026, 11, 1)))
        assertTrue(!vm.current().showFromPicker)
        vm.onAction(ExportAction.OnToClick)
        vm.onAction(ExportAction.OnPickerDismiss)
        assertTrue(!vm.current().showToPicker)
    }
}
