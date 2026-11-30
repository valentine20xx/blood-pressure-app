package dev.bplog.app.ui.entry

import androidx.lifecycle.SavedStateHandle
import dev.bplog.app.R
import dev.bplog.app.domain.ReadingError
import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.Position
import dev.bplog.app.fakes.FakePhotoStore
import dev.bplog.app.fakes.FakeReadingLocalDataSource
import dev.bplog.app.fakes.FixedClock
import dev.bplog.app.fakes.MainDispatcherRule
import dev.bplog.app.ui.entry.EditReadingAction.OnArmClick
import dev.bplog.app.ui.entry.EditReadingAction.OnDatePicked
import dev.bplog.app.ui.entry.EditReadingAction.OnDiastolicChange
import dev.bplog.app.ui.entry.EditReadingAction.OnNoteChange
import dev.bplog.app.ui.entry.EditReadingAction.OnPositionClick
import dev.bplog.app.ui.entry.EditReadingAction.OnPulseChange
import dev.bplog.app.ui.entry.EditReadingAction.OnSaveClick
import dev.bplog.app.ui.entry.EditReadingAction.OnSystolicChange
import dev.bplog.app.ui.entry.EditReadingAction.OnTimePicked
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditReadingViewModelNewTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val clock = FixedClock()
    private val dataSource = FakeReadingLocalDataSource()

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()) =
        EditReadingViewModel(handle, null, dataSource, clock.clock, clock.zoneProvider, FakePhotoStore())

    private fun EditReadingViewModel.act(vararg actions: EditReadingAction) = actions.forEach(::onAction)

    @Test
    fun newFormDefaultsToNowInTheCurrentZone() {
        val state = viewModel().state.value
        assertEquals(clock.now, state.measuredAt)
        assertEquals(ZoneId.of("Europe/Berlin"), state.zoneId)
        assertEquals("", state.systolic)
        assertNull(state.arm)
        assertTrue(state.errors.isEmpty())
    }

    @Test
    fun validSaveStoresTheReadingAndSignalsSaved() = runTest {
        val vm = viewModel()
        vm.act(
            OnSystolicChange("128"), OnDiastolicChange("82"), OnPulseChange("70"),
            OnArmClick(Arm.LEFT), OnPositionClick(Position.SITTING), OnNoteChange("  after coffee "), OnSaveClick,
        )

        assertEquals(EditReadingEvent.Saved, vm.events.first())
        val saved = dataSource.all.single()
        assertEquals(128, saved.systolic)
        assertEquals(82, saved.diastolic)
        assertEquals(70, saved.pulse)
        assertEquals(Arm.LEFT, saved.arm)
        assertEquals(Position.SITTING, saved.position)
        assertEquals("after coffee", saved.note)
        assertEquals(clock.now, saved.measuredAt)
        assertEquals(ZoneId.of("Europe/Berlin"), saved.zoneId)
        assertEquals(clock.now, saved.createdAt)
        assertEquals(saved.createdAt, saved.updatedAt)
    }

    @Test
    fun emptyOptionalFieldsAreStoredAsNull() = runTest {
        val vm = viewModel()
        vm.act(OnSystolicChange("120"), OnDiastolicChange("80"), OnNoteChange("   "), OnSaveClick)

        assertEquals(EditReadingEvent.Saved, vm.events.first())
        val saved = dataSource.all.single()
        assertNull(saved.pulse)
        assertNull(saved.arm)
        assertNull(saved.position)
        assertNull(saved.note)
    }

    @Test
    fun clickingASelectedOptionClearsIt() {
        val vm = viewModel()
        vm.act(OnArmClick(Arm.LEFT), OnArmClick(Arm.LEFT), OnPositionClick(Position.LYING), OnPositionClick(Position.SITTING))
        assertNull(vm.state.value.arm)
        assertEquals(Position.SITTING, vm.state.value.position)
    }

    @Test
    fun invalidSaveShowsAllErrorsAndKeepsValues() {
        val vm = viewModel()
        vm.act(OnSystolicChange("80"), OnDiastolicChange("120"), OnPulseChange("300"), OnSaveClick)

        val state = vm.state.value
        assertEquals(listOf(ReadingError.SystolicNotAboveDiastolic, ReadingError.PulseOutOfRange(30, 220)), state.errors)
        assertEquals("80", state.systolic)
        assertEquals("120", state.diastolic)
        assertEquals("300", state.pulse)
        assertTrue(dataSource.all.isEmpty())
    }

    @Test
    fun errorsAreShownUnderTheirFieldAsUiText() {
        val vm = viewModel()
        vm.act(OnSystolicChange("80"), OnDiastolicChange("120"), OnSaveClick)
        val state = vm.state.value
        assertEquals(UiText.StringResource(R.string.error_systolic_not_above_diastolic), state.systolicError)
        assertNull(state.diastolicError, "the relation error is shown under systolic only")
    }

    @Test
    fun editingAFieldClearsItsErrors() {
        val vm = viewModel()
        vm.act(OnDiastolicChange("80"), OnPulseChange("300"), OnSaveClick)
        assertEquals(listOf(ReadingError.SystolicRequired, ReadingError.PulseOutOfRange(30, 220)), vm.state.value.errors)

        vm.onAction(OnSystolicChange("1"))
        assertEquals(listOf(ReadingError.PulseOutOfRange(30, 220)), vm.state.value.errors)
    }

    @Test
    fun numberFieldsAcceptDigitsOnlyUpToThreeCharacters() {
        val vm = viewModel()
        vm.onAction(OnSystolicChange("12a8"))
        assertEquals("128", vm.state.value.systolic)
        vm.onAction(OnSystolicChange("1289"))
        assertEquals("128", vm.state.value.systolic)
    }

    @Test
    fun changingDateAndTimeUsesTheReadingZone() = runTest {
        val vm = viewModel()
        vm.act(OnDatePicked(LocalDate.of(2026, 11, 27)), OnTimePicked(hour = 7, minute = 15))
        val expected = ZonedDateTime.of(2026, 11, 27, 7, 15, 0, 0, ZoneId.of("Europe/Berlin")).toInstant()
        assertEquals(expected, vm.state.value.measuredAt)

        vm.act(OnSystolicChange("125"), OnDiastolicChange("78"), OnSaveClick)
        assertEquals(EditReadingEvent.Saved, vm.events.first())
        assertEquals(expected, dataSource.all.single().measuredAt)
        // createdAt is the save time, not the measurement time.
        assertEquals(clock.now, dataSource.all.single().createdAt)
    }

    @Test
    fun pickersOpenAndClose() {
        val vm = viewModel()
        vm.onAction(EditReadingAction.OnDateClick)
        assertTrue(vm.state.value.showDatePicker)
        vm.onAction(OnDatePicked(LocalDate.of(2026, 11, 20)))
        assertTrue(!vm.state.value.showDatePicker)
        vm.onAction(EditReadingAction.OnTimeClick)
        vm.onAction(EditReadingAction.OnPickerDismiss)
        assertTrue(!vm.state.value.showTimePicker)
    }

    @Test
    fun futureTimeIsRejected() {
        val vm = viewModel()
        vm.act(OnSystolicChange("120"), OnDiastolicChange("80"), OnDatePicked(LocalDate.of(2026, 11, 29)), OnSaveClick)
        assertEquals(listOf(ReadingError.MeasuredInFuture), vm.state.value.errors)
    }

    @Test
    fun failedWriteKeepsValuesAndShowsError() = runTest {
        dataSource.failWrites = true
        val vm = viewModel()
        vm.act(OnSystolicChange("120"), OnDiastolicChange("80"), OnSaveClick)

        assertEquals(EditReadingEvent.ShowError(UiText.StringResource(R.string.error_disk_full)), vm.events.first())
        assertTrue(!vm.state.value.isSaving)
        assertEquals("120", vm.state.value.systolic)
        assertTrue(dataSource.all.isEmpty())
    }

    @Test
    fun savingTwiceQuicklyStoresOnce() = runTest {
        val vm = viewModel()
        vm.act(OnSystolicChange("120"), OnDiastolicChange("80"), OnSaveClick, OnSaveClick)
        assertEquals(1, dataSource.all.size)
        assertEquals(Instant.parse("2026-11-28T08:30:00Z"), dataSource.all.single().measuredAt)
    }

    @Test
    fun typedValuesSurviveProcessDeath() {
        val handle = SavedStateHandle()
        viewModel(handle).act(
            OnSystolicChange("131"), OnDiastolicChange("86"), OnPulseChange("70"), OnNoteChange("evening"),
            OnArmClick(Arm.RIGHT), OnDatePicked(LocalDate.of(2026, 11, 26)),
        )

        // A new ViewModel with the same handle stands in for the restored process.
        clock.now = Instant.parse("2026-11-28T12:00:00Z")
        val restored = viewModel(handle).state.value
        assertEquals("131", restored.systolic)
        assertEquals("86", restored.diastolic)
        assertEquals("70", restored.pulse)
        assertEquals("evening", restored.note)
        assertEquals(Arm.RIGHT, restored.arm)
        assertEquals(LocalDate.of(2026, 11, 26), restored.localDateTime.toLocalDate())
    }

    @Test
    fun draftIsClearedAfterSaving() = runTest {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.act(OnSystolicChange("120"), OnDiastolicChange("80"), OnSaveClick)
        assertEquals(EditReadingEvent.Saved, vm.events.first())

        assertEquals("", viewModel(handle).state.value.systolic)
    }
}
