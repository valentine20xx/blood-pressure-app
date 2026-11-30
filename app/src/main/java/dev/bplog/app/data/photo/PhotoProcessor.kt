package dev.bplog.app.data.photo

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import dev.bplog.app.domain.PhotoError
import dev.bplog.app.domain.PhotoSizing
import dev.bplog.app.domain.util.Result
import java.io.File
import java.io.IOException

/**
 * Turns any image into the stored form of a reading photo (specs/002-reading-photo research P3,
 * data-model.md "Reading photo" Format): upright pixels, longest edge at most
 * [PhotoSizing.MAX_EDGE], JPEG quality [JPEG_QUALITY], and no EXIF at all, so location and
 * device details never reach app storage (FR-017). Blocking: call it off the main thread.
 */
class PhotoProcessor(private val resolver: ContentResolver) {

    /** The source's raw EXIF capture date ("yyyy:MM:dd HH:mm:ss") and offset ("+01:00"). */
    data class Processed(val exifDateTime: String?, val exifOffset: String?)

    fun process(source: Uri, target: File): Result<Processed, PhotoError> {
        val temp = File(target.parentFile, target.name + ".tmp")
        return try {
            val exif = readExif(source)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            // With inJustDecodeBounds the result is always null; only the bounds are filled in.
            val stream = resolver.openInputStream(source) ?: return Result.Error(PhotoError.Unreadable)
            stream.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return Result.Error(PhotoError.Unreadable)

            val sample = PhotoSizing.sampleSize(bounds.outWidth, bounds.outHeight, PhotoSizing.MAX_EDGE)
            val decoded = resolver.openInputStream(source)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return Result.Error(PhotoError.Unreadable)

            val upright = transform(decoded, exif.orientation)
            target.parentFile?.mkdirs()
            val written = temp.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            upright.recycle()
            if (!written || !temp.renameTo(target)) {
                temp.delete()
                return Result.Error(PhotoError.Unknown)
            }
            Result.Success(Processed(exif.dateTime, exif.offset))
        } catch (e: IOException) {
            temp.delete()
            val dir = target.parentFile ?: temp
            Result.Error(if (dir.usableSpace < LOW_SPACE_BYTES) PhotoError.DiskFull else PhotoError.Unknown)
        } catch (e: SecurityException) {
            Result.Error(PhotoError.Unreadable)
        } catch (e: OutOfMemoryError) {
            temp.delete()
            Result.Error(PhotoError.Unknown)
        }
    }

    private data class Exif(val orientation: Int, val dateTime: String?, val offset: String?)

    private fun readExif(source: Uri): Exif = try {
        resolver.openInputStream(source)?.use { stream ->
            val exif = ExifInterface(stream)
            Exif(
                orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL),
                dateTime = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),
                offset = exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL),
            )
        } ?: NO_EXIF
    } catch (e: IOException) {
        NO_EXIF // not a format with EXIF; decoding decides whether it is an image
    }

    /** Applies the EXIF orientation to the pixels and scales to the target size in one pass. */
    private fun transform(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        val swapsEdges = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> { matrix.setRotate(90f); true }
            ExifInterface.ORIENTATION_ROTATE_180 -> { matrix.setRotate(180f); false }
            ExifInterface.ORIENTATION_ROTATE_270 -> { matrix.setRotate(270f); true }
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> { matrix.setScale(-1f, 1f); false }
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> { matrix.setScale(1f, -1f); false }
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f); true }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(270f); matrix.postScale(-1f, 1f); true }
            else -> false
        }
        val width = if (swapsEdges) bitmap.height else bitmap.width
        val height = if (swapsEdges) bitmap.width else bitmap.height
        val (targetWidth, _) = PhotoSizing.targetSize(width, height, PhotoSizing.MAX_EDGE)
        val scale = targetWidth.toFloat() / width
        if (scale < 1f) matrix.postScale(scale, scale)
        if (matrix.isIdentity) return bitmap
        val result = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (result !== bitmap) bitmap.recycle()
        return result
    }

    companion object {
        const val JPEG_QUALITY = 85
        private const val LOW_SPACE_BYTES = 5L * 1024 * 1024
        private val NO_EXIF = Exif(ExifInterface.ORIENTATION_NORMAL, null, null)
    }
}
