package dev.bplog.app.ui.entry

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.bplog.app.R
import dev.bplog.app.domain.PhotoError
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
import dev.bplog.app.ui.util.UiText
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

    // User story 3: choose an image, replace, remove (FR-002, FR-008, FR-009; data-model.md
    // "Lifecycle (additions)").

    @Test
    fun chosenImageSetsTheTimeOfANewReading() = runTest {
        // The fixed clock reads 2026-11-28T08:30Z, so the photo is from the day before.
        photoStore.exifDateTime = "2026:11:27 08:15:00"
        photoStore.exifOffset = "+01:00"
        val vm = viewModel()
        vm.act(EditReadingAction.OnImagePicked("content://media/picker/0/42"))

        assertEquals(listOf("content://media/picker/0/42"), photoStore.imported)
        assertEquals(photoStore.stored.single(), vm.state.value.photo)
        assertEquals(Instant.parse("2026-11-27T07:15:00Z"), vm.state.value.measuredAt)
        assertEquals(EditReadingEvent.ShowMessage(UiText.StringResource(R.string.photo_time_set)), vm.events.first())
    }

    @Test
    fun chosenImageKeepsATimeTheUserPicked() = runTest {
        photoStore.exifDateTime = "2026:11:27 08:15:00"
        val vm = viewModel()
        vm.act(EditReadingAction.OnTimePicked(6, 45))
        val picked = vm.state.value.measuredAt

        vm.act(EditReadingAction.OnImagePicked("content://picked"))

        assertEquals(picked, vm.state.value.measuredAt)
        assertTrue(vm.state.value.hasPhoto)
    }

    @Test
    fun chosenImageWithoutCaptureTimeLeavesTheTimeAtNowWithoutAMessage() = runTest {
        val vm = viewModel()
        vm.act(EditReadingAction.OnImagePicked("content://picked"))

        assertEquals(clock.now, vm.state.value.measuredAt)
        vm.act(OnSaveClick)
        assertEquals(EditReadingEvent.Saved, vm.events.first(), "no \"time set\" message came before")
    }

    @Test
    fun choosingAnImageWhileEditingNeverChangesTheTime() = runTest {
        photoStore.exifDateTime = "2026:11:01 08:15:00"
        val original = dataSource.seed(typedReading())
        val vm = viewModel(readingId = original.id)

        vm.act(EditReadingAction.OnImagePicked("content://picked"), OnSaveClick)

        assertEquals(EditReadingEvent.Saved, vm.events.first())
        val saved = dataSource.all.single()
        assertEquals(original.measuredAt, saved.measuredAt)
        assertEquals(128, saved.systolic)
        assertEquals(photoStore.stored.single(), saved.photo)
    }

    @Test
    fun replacingAPhotoDeletesTheOldOneOnlyAfterSaving() = runTest {
        val oldPhoto = photoStore.newRef()
        val original = dataSource.seed(typedReading().copy(photo = oldPhoto))
        val vm = viewModel(readingId = original.id)

        vm.act(EditReadingAction.OnImagePicked("content://new"))
        advanceUntilIdle()
        assertTrue(photoStore.deleted.isEmpty(), "nothing is deleted before saving")

        vm.act(OnSaveClick)
        vm.events.first()
        advanceUntilIdle()

        assertEquals(listOf(oldPhoto), photoStore.deleted)
        assertEquals(photoStore.stored.single(), dataSource.all.single().photo)
    }

    @Test
    fun cancellingAReplacementKeepsTheOldPhotoAndDeletesTheNewOne() = runTest {
        val oldPhoto = photoStore.newRef()
        val original = dataSource.seed(typedReading().copy(photo = oldPhoto))
        val vm = viewModel(readingId = original.id, cleanupScope = this)
        vm.act(EditReadingAction.OnImagePicked("content://new"))
        val newPhoto = vm.state.value.photo

        clear(vm)
        advanceUntilIdle()

        assertEquals(listOf(newPhoto), photoStore.deleted)
        assertEquals(oldPhoto, dataSource.all.single().photo)
    }

    @Test
    fun removingThePhotoIsBlockedWithoutBothValues() = runTest {
        val photo = photoStore.newRef()
        val vm = viewModel()
        vm.act(OnPhotoCaptured(photo), OnSystolicChange("128"), EditReadingAction.OnRemovePhotoClick)

        assertEquals(photo, vm.state.value.photo)
        assertEquals(EditReadingEvent.ShowMessage(UiText.StringResource(R.string.photo_remove_blocked)), vm.events.first())
        assertTrue(photoStore.deleted.isEmpty())
    }

    @Test
    fun removingAStoredPhotoDeletesItAfterSaving() = runTest {
        val photo = photoStore.newRef()
        val original = dataSource.seed(typedReading().copy(photo = photo))
        val vm = viewModel(readingId = original.id)

        vm.act(EditReadingAction.OnRemovePhotoClick)
        assertNull(vm.state.value.photo)
        assertTrue(photoStore.deleted.isEmpty())

        vm.act(OnSaveClick)
        vm.events.first()
        advanceUntilIdle()

        assertNull(dataSource.all.single().photo)
        assertEquals(listOf(photo), photoStore.deleted)
    }

    @Test
    fun removingADraftPhotoDeletesItRightAway() = runTest {
        val draft = photoStore.newRef()
        val vm = viewModel()
        vm.act(OnPhotoCaptured(draft), OnSystolicChange("128"), EditReadingAction.OnDiastolicChange("82"))
        vm.act(EditReadingAction.OnRemovePhotoClick)
        advanceUntilIdle()

        assertNull(vm.state.value.photo)
        assertEquals(listOf(draft), photoStore.deleted)
    }

    @Test
    fun importErrorIsShownAndTheFormIsUnchanged() = runTest {
        photoStore.importError = PhotoError.Unreadable
        val vm = viewModel()
        vm.act(EditReadingAction.OnImagePicked("content://not-an-image"))

        assertNull(vm.state.value.photo)
        assertFalse(vm.state.value.isImportingPhoto)
        assertEquals(EditReadingEvent.ShowError(UiText.StringResource(R.string.photo_error_unreadable)), vm.events.first())
    }

    private fun typedReading() = Reading(
        systolic = 128, diastolic = 82, pulse = null,
        measuredAt = Instant.parse("2026-11-20T07:00:00Z"), zoneId = ZoneId.of("Europe/Berlin"),
        arm = null, position = null, note = null,
        createdAt = Instant.parse("2026-11-20T07:00:30Z"), updatedAt = Instant.parse("2026-11-20T07:00:30Z"),
    )
}
