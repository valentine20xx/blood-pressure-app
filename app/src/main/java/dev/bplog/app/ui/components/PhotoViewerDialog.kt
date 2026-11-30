package dev.bplog.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.bplog.app.R
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.ui.TestTags
import dev.bplog.app.ui.theme.BpLogTheme
import java.util.Locale

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 6f
private const val DOUBLE_TAP_ZOOM = 3f

/**
 * Full-screen photo of the monitor display (specs/002-reading-photo FR-010, contracts/
 * ui-navigation.md "Photo viewer"): pinch to zoom 1×–6×, double-tap for 1× / 3×, drag to pan,
 * plus Zoom in / Zoom out buttons for people who can't pinch (FR-021). Back closes it.
 */
@Composable
fun PhotoViewerDialog(
    photo: PhotoRef,
    contentDescription: String,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by rememberSaveable { mutableFloatStateOf(MIN_ZOOM) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        var size by remember { mutableStateOf(IntSize.Zero) }

        /** Keeps the zoomed image covering the screen: no panning past its edges. */
        fun clamp(o: Offset, s: Float): Offset {
            val maxX = (s - 1f) * size.width / 2f
            val maxY = (s - 1f) * size.height / 2f
            return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
        }

        fun zoomTo(s: Float) {
            scale = s.coerceIn(MIN_ZOOM, MAX_ZOOM)
            offset = clamp(offset, scale)
        }

        val zoomText = stringResource(R.string.photo_zoom_state, formatZoom(scale))
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { size = it }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { zoomTo(if (scale > MIN_ZOOM) MIN_ZOOM else DOUBLE_TAP_ZOOM) })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                        offset = clamp(offset + pan, scale)
                    }
                },
        ) {
            PhotoImage(
                photo = photo,
                contentDescription = contentDescription,
                maxDecodeEdgePx = 2048,
                placeholderColor = Color.Black,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(TestTags.PHOTO_VIEWER)
                    .semantics { stateDescription = zoomText }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .systemBarsPadding()
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape),
            ) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.photo_close), tint = Color.White)
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .systemBarsPadding()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            ) {
                FilledTonalIconButton(onClick = { zoomTo(scale - 1f) }, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.ZoomOut, contentDescription = stringResource(R.string.photo_zoom_out))
                }
                FilledTonalIconButton(onClick = { zoomTo(scale + 1f) }, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.ZoomIn, contentDescription = stringResource(R.string.photo_zoom_in))
                }
            }
        }
    }
}

/** "2" for whole numbers, "2.4" otherwise. */
private fun formatZoom(scale: Float): String {
    val rounded = Math.round(scale * 10f) / 10f
    return if (rounded % 1f == 0f) rounded.toInt().toString() else String.format(Locale.ROOT, "%.1f", rounded)
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun PhotoViewerDialogPreview() {
    BpLogTheme(dynamicColor = false) {
        PhotoViewerDialog(
            photo = PhotoRef("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg"),
            contentDescription = "Photo of the monitor display",
            onDismiss = {},
        )
    }
}
