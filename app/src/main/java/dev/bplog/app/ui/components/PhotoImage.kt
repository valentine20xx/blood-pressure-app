package dev.bplog.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.bplog.app.data.photo.FilePhotoStore
import dev.bplog.app.domain.PhotoSizing
import dev.bplog.app.domain.model.PhotoRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * A stored photo of the monitor display (specs/002-reading-photo research P10). Decoded off the
 * main thread at a sample size that fits [maxDecodeEdgePx], so no image library is needed.
 */
@Composable
fun PhotoImage(
    photo: PhotoRef,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    maxDecodeEdgePx: Int = 1024,
    contentScale: ContentScale = ContentScale.Fit,
    placeholderColor: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, photo, maxDecodeEdgePx) {
        value = withContext(Dispatchers.IO) {
            decodeSampled(File(FilePhotoStore.photosDir(context), photo.fileName), maxDecodeEdgePx)
        }
    }
    Box(
        modifier = modifier
            .background(placeholderColor)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(bitmap = image, contentDescription = null, contentScale = contentScale, modifier = Modifier.fillMaxSize())
        } else {
            CircularProgressIndicator()
        }
    }
}

private fun decodeSampled(file: File, maxEdge: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = PhotoSizing.sampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
    }
    return BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
}
