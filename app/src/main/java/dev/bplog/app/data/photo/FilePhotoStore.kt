package dev.bplog.app.data.photo

import android.content.Context
import androidx.core.net.toUri
import dev.bplog.app.domain.ImportedPhoto
import dev.bplog.app.domain.PhotoError
import dev.bplog.app.domain.PhotoStore
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.UUID

/**
 * [PhotoStore] over app-private files (specs/002-reading-photo research P4, P9): one
 * "<uuid>.jpg" per reading in `filesDir/photos/`, never in shared storage or the gallery.
 * Backup rules exclude this folder from cloud backup.
 */
class FilePhotoStore(
    context: Context,
    private val photosDir: File = photosDir(context),
) : PhotoStore {

    private val processor = PhotoProcessor(context.applicationContext.contentResolver)

    override suspend fun import(sourceUri: String): Result<ImportedPhoto, PhotoError> = withContext(Dispatchers.IO) {
        photosDir.mkdirs()
        val photo = PhotoRef("${UUID.randomUUID()}.jpg")
        when (val result = processor.process(sourceUri.toUri(), fileFor(photo))) {
            is Result.Success -> Result.Success(ImportedPhoto(photo, result.data.exifDateTime, result.data.exifOffset))
            is Result.Error -> result
        }
    }

    override suspend fun delete(photo: PhotoRef) {
        withContext(Dispatchers.IO) { fileFor(photo).delete() }
    }

    override suspend fun deleteOrphans(keep: Set<PhotoRef>, olderThan: Instant) {
        withContext(Dispatchers.IO) {
            val keepNames = keep.mapTo(HashSet()) { it.fileName }
            photosDir.listFiles()?.forEach { file ->
                if (file.name !in keepNames && file.lastModified() < olderThan.toEpochMilli()) file.delete()
            }
        }
    }

    /** The file for [photo]; always directly inside the photo folder (PhotoRef forbids paths). */
    fun fileFor(photo: PhotoRef): File = File(photosDir, photo.fileName)

    companion object {
        const val PHOTOS_DIR = "photos"
        private const val CAMERA_DIR = "camera"
        private const val CAPTURE_FILE = "capture.jpg"

        fun photosDir(context: Context): File = File(context.filesDir, PHOTOS_DIR)

        /** Folder in cacheDir where the camera screen writes its temporary capture. */
        fun cameraDir(context: Context): File = File(context.cacheDir, CAMERA_DIR)

        fun captureFile(context: Context): File = File(cameraDir(context), CAPTURE_FILE)
    }
}
