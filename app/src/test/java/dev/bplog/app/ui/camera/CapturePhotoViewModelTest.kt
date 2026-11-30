package dev.bplog.app.ui.camera

import dev.bplog.app.R
import dev.bplog.app.domain.PhotoError
import dev.bplog.app.fakes.FakePhotoStore
import dev.bplog.app.fakes.MainDispatcherRule
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Camera screen (specs/002-reading-photo contracts/ui-navigation.md "New route", research P1, P3). */
class CapturePhotoViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val photoStore = FakePhotoStore()
    private fun viewModel() = CapturePhotoViewModel(photoStore)

    @Test
    fun shutterStartsProcessingAndAsksToTakeThePicture() = runTest {
        val vm = viewModel()
        vm.onAction(CapturePhotoAction.OnShutterClick)

        assertTrue(vm.state.value.isProcessing)
        assertEquals(CapturePhotoEvent.TakePicture, vm.events.first())
    }

    @Test
    fun secondShutterWhileProcessingIsIgnored() = runTest {
        val vm = viewModel()
        vm.onAction(CapturePhotoAction.OnShutterClick)
        vm.events.first()
        vm.onAction(CapturePhotoAction.OnShutterClick)
        vm.onAction(CapturePhotoAction.OnCaptured("file:///cache/camera/capture.jpg"))

        // The next event is the result, not a second TakePicture.
        assertIs<CapturePhotoEvent.Captured>(vm.events.first())
    }

    @Test
    fun capturedFileIsStoredAndReturned() = runTest {
        val vm = viewModel()
        vm.onAction(CapturePhotoAction.OnShutterClick)
        vm.events.first()
        vm.onAction(CapturePhotoAction.OnCaptured("file:///cache/camera/capture.jpg"))

        val captured = assertIs<CapturePhotoEvent.Captured>(vm.events.first())
        assertEquals(listOf("file:///cache/camera/capture.jpg"), photoStore.imported)
        assertTrue(captured.photo in photoStore.stored)
        assertNull(vm.state.value.error)
    }

    @Test
    fun importErrorIsShownAndTheShutterWorksAgain() = runTest {
        photoStore.importError = PhotoError.DiskFull
        val vm = viewModel()
        vm.onAction(CapturePhotoAction.OnShutterClick)
        vm.onAction(CapturePhotoAction.OnCaptured("file:///cache/camera/capture.jpg"))

        assertFalse(vm.state.value.isProcessing)
        assertEquals(UiText.StringResource(R.string.photo_error_disk_full), vm.state.value.error)
    }

    @Test
    fun failedCaptureShowsAnErrorAndAllowsRetry() = runTest {
        val vm = viewModel()
        vm.onAction(CapturePhotoAction.OnShutterClick)
        vm.onAction(CapturePhotoAction.OnCaptureFailed)

        assertFalse(vm.state.value.isProcessing)
        assertEquals(UiText.StringResource(R.string.photo_error_unknown), vm.state.value.error)
        vm.onAction(CapturePhotoAction.OnShutterClick)
        assertTrue(vm.state.value.isProcessing)
        assertNull(vm.state.value.error)
    }

    @Test
    fun unavailableCameraDisablesTheShutter() = runTest {
        val vm = viewModel()
        vm.onAction(CapturePhotoAction.OnCameraUnavailable)

        assertFalse(vm.state.value.canTakePicture)
        assertEquals(UiText.StringResource(R.string.photo_error_camera_unavailable), vm.state.value.error)
        vm.onAction(CapturePhotoAction.OnShutterClick)
        assertFalse(vm.state.value.isProcessing)
    }

    @Test
    fun closeLeavesTheScreen() = runTest {
        val vm = viewModel()
        vm.onAction(CapturePhotoAction.OnCloseClick)
        assertEquals(CapturePhotoEvent.Closed, vm.events.first())
    }
}
