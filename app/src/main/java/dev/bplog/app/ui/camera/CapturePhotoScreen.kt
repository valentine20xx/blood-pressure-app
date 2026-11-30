package dev.bplog.app.ui.camera

import android.net.Uri
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview as CameraPreview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.bplog.app.R
import dev.bplog.app.data.photo.FilePhotoStore
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.ui.AppViewModelFactory
import dev.bplog.app.ui.TestTags
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.ObserveAsEvents
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext

/**
 * In-app camera (specs/002-reading-photo research P1): the photo never passes through another
 * app, so it can't end up in the gallery. Binds CameraX to this screen's lifecycle, writes the
 * picture to a temporary file in the cache, and hands the stored photo back (research P11).
 */
@Composable
fun CapturePhotoRoot(
    onCaptured: (PhotoRef) -> Unit,
    onClose: () -> Unit,
    viewModel: CapturePhotoViewModel = viewModel(factory = AppViewModelFactory.Default),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var surfaceRequest by remember { mutableStateOf<SurfaceRequest?>(null) }
    val preview = remember { CameraPreview.Builder().build().apply { setSurfaceProvider { surfaceRequest = it } } }
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }

    LaunchedEffect(lifecycleOwner) {
        val provider = try {
            ProcessCameraProvider.awaitInstance(context)
        } catch (e: Exception) {
            viewModel.onAction(CapturePhotoAction.OnCameraUnavailable)
            return@LaunchedEffect
        }
        val selector = listOf(CameraSelector.DEFAULT_BACK_CAMERA, CameraSelector.DEFAULT_FRONT_CAMERA)
            .firstOrNull { runCatching { provider.hasCamera(it) }.getOrDefault(false) }
        if (selector == null) {
            viewModel.onAction(CapturePhotoAction.OnCameraUnavailable)
            return@LaunchedEffect
        }
        try {
            // CameraX requires the main thread for binding and unbinding.
            withContext(Dispatchers.Main) { provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture) }
        } catch (e: Exception) {
            viewModel.onAction(CapturePhotoAction.OnCameraUnavailable)
            return@LaunchedEffect
        }
        try {
            awaitCancellation()
        } finally {
            withContext(NonCancellable + Dispatchers.Main) { provider.unbind(preview, imageCapture) }
        }
    }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            CapturePhotoEvent.TakePicture -> {
                val file = FilePhotoStore.captureFile(context).apply { parentFile?.mkdirs() }
                imageCapture.takePicture(
                    ImageCapture.OutputFileOptions.Builder(file).build(),
                    ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                            viewModel.onAction(CapturePhotoAction.OnCaptured(Uri.fromFile(file).toString()))
                        }

                        override fun onError(exception: ImageCaptureException) {
                            file.delete()
                            viewModel.onAction(CapturePhotoAction.OnCaptureFailed)
                        }
                    },
                )
            }
            is CapturePhotoEvent.Captured -> {
                // The stored copy has no metadata; the raw capture must not stay in the cache.
                FilePhotoStore.captureFile(context).delete()
                onCaptured(event.photo)
            }
            CapturePhotoEvent.Closed -> onClose()
        }
    }

    CapturePhotoScreen(
        state = state,
        viewfinder = {
            surfaceRequest?.let { CameraXViewfinder(surfaceRequest = it, modifier = Modifier.fillMaxSize()) }
        },
        onAction = viewModel::onAction,
    )
}

/** Stateless camera layout; [viewfinder] is the live camera image (a placeholder in previews). */
@Composable
fun CapturePhotoScreen(
    state: CapturePhotoState,
    viewfinder: @Composable () -> Unit,
    onAction: (CapturePhotoAction) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        viewfinder()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onAction(CapturePhotoAction.OnCloseClick) },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                        .testTag(TestTags.CAMERA_CLOSE),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.camera_close), tint = Color.White)
                }
                Text(
                    text = stringResource(R.string.camera_hint),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .background(Color.Black.copy(alpha = 0.5f), MaterialTheme.shapes.small)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .semantics { heading() },
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                state.error?.asString()?.let { error ->
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .padding(12.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
                ShutterButton(enabled = state.canTakePicture, processing = state.isProcessing) {
                    onAction(CapturePhotoAction.OnShutterClick)
                }
            }
        }
    }
}

/** 72dp round shutter labelled "Take photo" for screen readers. */
@Composable
private fun ShutterButton(enabled: Boolean, processing: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.camera_shutter)
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (enabled) Color.White else Color.Gray,
        border = BorderStroke(4.dp, Color.White.copy(alpha = 0.6f)),
        modifier = Modifier
            .size(72.dp)
            .semantics { contentDescription = label }
            .testTag(TestTags.CAMERA_SHUTTER),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (processing) CircularProgressIndicator(modifier = Modifier.size(40.dp))
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun CapturePhotoScreenPreview() {
    BpLogTheme(dynamicColor = false) {
        CapturePhotoScreen(
            state = CapturePhotoState(),
            viewfinder = { Box(Modifier.fillMaxSize().background(Color.DarkGray)) },
            onAction = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun CapturePhotoScreenErrorPreview() {
    BpLogTheme(dynamicColor = false) {
        CapturePhotoScreen(
            state = CapturePhotoState(cameraAvailable = false, error = UiText.DynamicString("The camera isn’t available.")),
            viewfinder = { Box(Modifier.fillMaxSize().background(Color.DarkGray)) },
            onAction = {},
        )
    }
}
