package dev.bplog.app.ui.camera

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bplog.app.domain.PhotoError
import dev.bplog.app.domain.PhotoStore
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.util.Result
import dev.bplog.app.ui.util.UiText
import dev.bplog.app.ui.util.toUiText
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Stable
data class CapturePhotoState(
    /** A picture is being taken or stored; the shutter is disabled. */
    val isProcessing: Boolean = false,
    /** False when the camera couldn't be opened. */
    val cameraAvailable: Boolean = true,
    val error: UiText? = null,
) {
    val canTakePicture: Boolean get() = cameraAvailable && !isProcessing
}

sealed interface CapturePhotoAction {
    data object OnShutterClick : CapturePhotoAction

    /** The camera wrote the picture to [uri] (a temporary file). */
    data class OnCaptured(val uri: String) : CapturePhotoAction
    data object OnCaptureFailed : CapturePhotoAction
    data object OnCameraUnavailable : CapturePhotoAction
    data object OnCloseClick : CapturePhotoAction
}

sealed interface CapturePhotoEvent {
    /** The Root takes the picture with the bound camera. */
    data object TakePicture : CapturePhotoEvent

    /** The photo is stored; go back to the form with it. */
    data class Captured(val photo: PhotoRef) : CapturePhotoEvent
    data object Closed : CapturePhotoEvent
}

/**
 * In-app camera (specs/002-reading-photo research P1, contracts/ui-navigation.md "New route").
 * The Root owns the CameraX objects; this ViewModel owns the flow: shutter, then storing the
 * picture through [PhotoStore] (research P3), then handing back the stored photo.
 */
class CapturePhotoViewModel(private val photoStore: PhotoStore) : ViewModel() {

    private val _state = MutableStateFlow(CapturePhotoState())
    val state: StateFlow<CapturePhotoState> = _state.asStateFlow()

    private val _events = Channel<CapturePhotoEvent>(Channel.BUFFERED)
    val events: Flow<CapturePhotoEvent> = _events.receiveAsFlow()

    fun onAction(action: CapturePhotoAction) {
        when (action) {
            CapturePhotoAction.OnShutterClick -> {
                if (!_state.value.canTakePicture) return
                _state.update { it.copy(isProcessing = true, error = null) }
                viewModelScope.launch { _events.send(CapturePhotoEvent.TakePicture) }
            }
            is CapturePhotoAction.OnCaptured -> store(action.uri)
            CapturePhotoAction.OnCaptureFailed -> fail(PhotoError.Unknown)
            CapturePhotoAction.OnCameraUnavailable -> _state.update {
                it.copy(cameraAvailable = false, isProcessing = false, error = PhotoError.CameraUnavailable.toUiText())
            }
            CapturePhotoAction.OnCloseClick -> viewModelScope.launch { _events.send(CapturePhotoEvent.Closed) }
        }
    }

    private fun store(uri: String) {
        viewModelScope.launch {
            when (val result = photoStore.import(uri)) {
                is Result.Success -> _events.send(CapturePhotoEvent.Captured(result.data.photo))
                is Result.Error -> fail(result.error)
            }
        }
    }

    private fun fail(error: PhotoError) {
        _state.update { it.copy(isProcessing = false, error = error.toUiText()) }
    }
}
