package dev.bplog.app.ui.entry

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.bplog.app.domain.ReadingError
import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.fakes.FakePhotoStore
import dev.bplog.app.fakes.FakeReadingLocalDataSource
import dev.bplog.app.fakes.FixedClock
import dev.bplog.app.fakes.MainDispatcherRule
import dev.bplog.app.ui.entry.EditReadingAction.OnCameraPermissionDenied
import dev.bplog.app.ui.entry.EditReadingAction.OnPhotoCaptured
import dev.bplog.app.ui.entry.EditReadingAction.OnSaveClick
import dev.bplog.app.ui.entry.EditReadingAction.OnSystolicChange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Photo on the add form (specs/002-reading-photo user story 1; data-model.md "Validation rules"
 * and "Lifecycle (additions)").
 */
class EditReadingViewModelPhotoTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val clock = FixedClock()
    private val dataSource = FakeReadingLocalDataSource()
    private val photoStore = FakePhotoStore()

    private fun viewModel(
        handle: SavedStateHandle = SavedStateHandle(),
        readingId: Long? = null,
        cleanupScope: CoroutineScope? = null,
    ) = if (cleanupScope == null) {
        EditReadingViewModel(handle, readingId, dataSource, clock.clock, clock.zoneProvider, photoStore)
    } else {
        EditReadingViewModel(handle, readingId, dataSource, clock.clock, clock.zoneProvider, photoStore, cleanupScope)
    }

    private fun EditReadingViewModel.act(vararg actions: EditReadingAction) = actions.forEach(::onAction)

    /** Clears the ViewModel the way leaving the screen does. */
    private fun clear(vm: EditReadingViewModel) {
        val store = ViewModelStore()
        ViewModelProvider.create(store, viewModelFactory { initializer { vm } })[EditReadingViewModel::class]
        store.clear()
    }

    @Test
    fun photoOnlyReadingSavesWithoutValues() = runTest {
        val photo = photoStore.newRef()
        val vm = viewModel()
        vm.act(OnPhotoCaptured(photo), OnSaveClick)

        assertEquals(EditReadingEvent.Saved, vm.events.first())
        val stored = dataSource.all.single()
        assertNull(stored.systolic)
        assertNull(stored.diastolic)
        assertNull(stored.pulse)
        assertEquals(photo, stored.photo)
        assertEquals(clock.now, stored.measuredAt)
    }

    @Test
    fun photoReadingStillRangeChecksEnteredValues() = runTest {
        val photo = photoStore.newRef()
        val vm = viewModel()
        vm.act(OnPhotoCaptured(photo), OnSystolicChange("300"), OnSaveClick)

        assertEquals(listOf<ReadingError>(ReadingError.SystolicOutOfRange(60, 260)), vm.state.value.errors)
        assertEquals(photo, vm.state.value.photo)
        assertTrue(dataSource.all.isEmpty())
    }

    @Test
    fun withoutPhotoValuesAreRequiredAsBefore() = runTest {
        val vm = viewModel()
        vm.act(OnSaveClick)

        assertEquals(listOf(ReadingError.SystolicRequired, ReadingError.DiastolicRequired), vm.state.value.errors)
        assertFalse(vm.state.value.hasPhoto)
    }

    @Test
    fun capturingAPhotoClearsRequiredErrors() = runTest {
        val vm = viewModel()
        vm.act(OnSaveClick, OnPhotoCaptured(photoStore.newRef()))

        assertTrue(vm.state.value.errors.isEmpty())
    }

    @Test
    fun retakeDeletesThePreviousDraftPhoto() = runTest {
        val first = photoStore.newRef()
        val second = photoStore.newRef()
        val vm = viewModel()
        vm.act(OnPhotoCaptured(first), OnPhotoCaptured(second))
        advanceUntilIdle()

        assertEquals(second, vm.state.value.photo)
        assertEquals(listOf(first), photoStore.deleted)
    }

    @Test
    fun leavingWithoutSavingDeletesTheDraftPhoto() = runTest {
        val photo = photoStore.newRef()
        val vm = viewModel(cleanupScope = this)
        vm.act(OnPhotoCaptured(photo))

        clear(vm)
        advanceUntilIdle()

        assertEquals(listOf(photo), photoStore.deleted)
    }

    @Test
    fun savedPhotoIsKeptWhenTheScreenCloses() = runTest {
        val vm = viewModel(cleanupScope = this)
        vm.act(OnPhotoCaptured(photoStore.newRef()), OnSaveClick)
        vm.events.first()

        clear(vm)
        advanceUntilIdle()

        assertTrue(photoStore.deleted.isEmpty())
    }

    @Test
    fun draftPhotoSurvivesProcessDeath() = runTest {
        val handle = SavedStateHandle()
        val photo = photoStore.newRef()
        viewModel(handle).act(OnSystolicChange("128"), OnPhotoCaptured(photo))

        val restored = viewModel(handle).state.value
        assertEquals(photo, restored.photo)
        assertEquals("128", restored.systolic)
    }

    @Test
    fun deniedCameraPermissionIsShownUntilAPhotoArrives() = runTest {
        val vm = viewModel()
        vm.act(OnCameraPermissionDenied)
        assertTrue(vm.state.value.cameraPermissionDenied)

        vm.act(OnPhotoCaptured(photoStore.newRef()))
        assertFalse(vm.state.value.cameraPermissionDenied)
    }


    // User story 2: fill in values later from the photo (FR-010, FR-011).

    private suspend fun seedPhotoOnly() = dataSource.seed(
        Reading(
            systolic = null, diastolic = null, pulse = null,
            measuredAt = Instant.parse("2026-11-29T20:10:00Z"), zoneId = ZoneId.of("Asia/Tokyo"),
            arm = null, position = null, note = null,
            createdAt = Instant.parse("2026-11-29T20:10:30Z"), updatedAt = Instant.parse("2026-11-29T20:10:30Z"),
            photo = photoStore.newRef(),
        ),
    )

    @Test
    fun fillingInValuesKeepsThePhotoTimeZoneAndCreatedAt() = runTest {
        val original = seedPhotoOnly()
        clock.now = Instant.parse("2026-11-30T08:00:00Z")
        val vm = viewModel(readingId = original.id)
        assertEquals("", vm.state.value.systolic, "a missing value loads as an empty field, never \"null\"")
        assertEquals("", vm.state.value.diastolic)
        assertEquals(original.photo, vm.state.value.photo)

        vm.act(OnSystolicChange("135"), EditReadingAction.OnDiastolicChange("86"), OnSaveClick)

        assertEquals(EditReadingEvent.Saved, vm.events.first())
        val saved = dataSource.all.single()
        assertEquals(original.copy(systolic = 135, diastolic = 86, updatedAt = clock.now), saved)
        assertEquals(BpCategory.HighNormal, saved.category)
        assertTrue(photoStore.deleted.isEmpty(), "the reading's own photo is kept")
    }

    @Test
    fun leavingAnEditedPhotoReadingKeepsItsPhoto() = runTest {
        val original = seedPhotoOnly()
        val vm = viewModel(readingId = original.id, cleanupScope = this)

        clear(vm)
        advanceUntilIdle()

        assertTrue(photoStore.deleted.isEmpty())
    }

    @Test
    fun viewerOpensFromThePhotoAndCloses() = runTest {
        val vm = viewModel()
        vm.act(EditReadingAction.OnPhotoClick)
        assertFalse(vm.state.value.showPhotoViewer, "no photo, nothing to show")

        vm.act(OnPhotoCaptured(photoStore.newRef()), EditReadingAction.OnPhotoClick)
        assertTrue(vm.state.value.showPhotoViewer)

        vm.act(EditReadingAction.OnViewerDismiss)
        assertFalse(vm.state.value.showPhotoViewer)
    }
}
