package dev.bplog.app.ui.entry

import androidx.lifecycle.SavedStateHandle
import dev.bplog.app.domain.ReadingError
import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.fakes.FakePhotoStore
import dev.bplog.app.fakes.FakeReadingLocalDataSource
import dev.bplog.app.fakes.FixedClock
import dev.bplog.app.fakes.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Edit mode of the reading form (user story 2, data-model.md "Lifecycle"). */
class EditReadingViewModelEditTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val clock = FixedClock()
    private val dataSource = FakeReadingLocalDataSource()

    private val tokyo = ZoneId.of("Asia/Tokyo")
    private val measured = Instant.parse("2026-11-20T22:15:00Z")
    private val created = Instant.parse("2026-11-20T22:16:30Z")

    private suspend fun seed(): Reading = dataSource.seed(
        Reading(
            systolic = 135, diastolic = 85, pulse = 66, measuredAt = measured, zoneId = tokyo,
            arm = Arm.RIGHT, position = Position.SITTING, note = "travel",
            createdAt = created, updatedAt = created,
        ),
    )

    private fun viewModel(id: Long?, handle: SavedStateHandle = SavedStateHandle()) =
        EditReadingViewModel(handle, id, dataSource, clock.clock, clock.zoneProvider, FakePhotoStore())

    @Test
    fun loadingFillsTheFormInTheReadingsOwnZone() = runTest {
        val original = seed()
        val state = viewModel(original.id).state.value

        assertTrue(state.isEditing)
        assertEquals("135", state.systolic)
        assertEquals("85", state.diastolic)
        assertEquals("66", state.pulse)
        assertEquals(Arm.RIGHT, state.arm)
        assertEquals(Position.SITTING, state.position)
        assertEquals("travel", state.note)
        assertEquals(measured, state.measuredAt)
        assertEquals(tokyo, state.zoneId)
        assertTrue(state.showZone, "Tokyo differs from the device zone (Berlin)")
        assertNotNull(state.zoneLabel)
    }

    @Test
    fun savingKeepsIdCreatedAtTimeAndZoneAndSetsUpdatedAt() = runTest {
        val original = seed()
        clock.now = Instant.parse("2026-11-28T09:00:00Z")
        val vm = viewModel(original.id)
        vm.onAction(EditReadingAction.OnDiastolicChange("88"))
        vm.onAction(EditReadingAction.OnSaveClick)

        assertEquals(EditReadingEvent.Saved, vm.events.first())
        assertEquals(1, dataSource.all.size)
        assertEquals(original.copy(diastolic = 88, updatedAt = clock.now), dataSource.all.single())
    }

    @Test
    fun editingTheTimeUsesTheReadingsOwnZone() = runTest {
        val original = seed()
        val vm = viewModel(original.id)
        vm.onAction(EditReadingAction.OnTimePicked(hour = 6, minute = 45))
        vm.onAction(EditReadingAction.OnSaveClick)

        assertEquals(EditReadingEvent.Saved, vm.events.first())
        val saved = dataSource.all.single()
        val expected = ZonedDateTime.of(LocalDate.of(2026, 11, 21), LocalTime.of(6, 45), tokyo).toInstant()
        assertEquals(expected, saved.measuredAt)
        assertEquals(tokyo, saved.zoneId)
        assertEquals(created, saved.createdAt)
    }

    @Test
    fun clearingOptionalFieldsStoresNull() = runTest {
        val original = seed()
        val vm = viewModel(original.id)
        vm.onAction(EditReadingAction.OnPulseChange(""))
        vm.onAction(EditReadingAction.OnArmClick(Arm.RIGHT)) // already selected → clears
        vm.onAction(EditReadingAction.OnNoteChange(""))
        vm.onAction(EditReadingAction.OnSaveClick)

        assertEquals(EditReadingEvent.Saved, vm.events.first())
        val saved = dataSource.all.single()
        assertNull(saved.pulse)
        assertNull(saved.arm)
        assertNull(saved.note)
    }

    @Test
    fun validationAppliesToEditsToo() = runTest {
        val original = seed()
        val vm = viewModel(original.id)
        vm.onAction(EditReadingAction.OnSystolicChange("80"))
        vm.onAction(EditReadingAction.OnSaveClick)

        assertEquals(listOf(ReadingError.SystolicNotAboveDiastolic), vm.state.value.errors)
        assertEquals(original, dataSource.all.single())
    }

    @Test
    fun deleteNeedsConfirmationThenAsksHistoryToDelete() = runTest {
        val original = seed()
        val vm = viewModel(original.id)
        vm.onAction(EditReadingAction.OnDeleteClick)
        assertTrue(vm.state.value.showDeleteConfirm)
        vm.onAction(EditReadingAction.OnDeleteConfirm)

        assertEquals(EditReadingEvent.DeleteRequested(original.id), vm.events.first())
        assertTrue(!vm.state.value.showDeleteConfirm)
        assertEquals(1, dataSource.all.size, "History does the delete, so undo works the same everywhere")
    }

    @Test
    fun unsavedEditsSurviveProcessDeath() = runTest {
        val original = seed()
        val handle = SavedStateHandle()
        viewModel(original.id, handle).onAction(EditReadingAction.OnSystolicChange("150"))

        val restored = viewModel(original.id, handle).state.value
        assertEquals("150", restored.systolic)
        assertEquals("85", restored.diastolic)
        assertTrue(restored.isEditing)
    }

    @Test
    fun missingReadingSignalsNotFound() = runTest {
        val vm = viewModel(999)
        assertEquals(EditReadingEvent.NotFound, vm.events.first())
    }

    @Test
    fun newReadingIsNotInEditMode() {
        val state = viewModel(null).state.value
        assertTrue(!state.isEditing)
        assertNull(state.zoneLabel)
    }
}
