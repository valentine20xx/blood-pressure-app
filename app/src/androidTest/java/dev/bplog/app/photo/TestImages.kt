package dev.bplog.app.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.exifinterface.media.ExifInterface
import dev.bplog.app.domain.PhotoError
import dev.bplog.app.domain.util.Result
import java.io.File

/**
 * Generates JPEG test images in code (no binary fixtures, research "Testing notes"): a white
 * picture with a drawn monitor display "128 / 82 / 70" and a red marker in the top-left corner
 * of the stored pixels, so tests can check orientation after processing.
 */
object TestImages {

    const val MARKER_SIZE_FRACTION = 0.1f

    fun jpeg(
        dir: File,
        name: String = "source.jpg",
        width: Int = 1200,
        height: Int = 900,
        orientation: Int = ExifInterface.ORIENTATION_NORMAL,
        withGpsAndDevice: Boolean = true,
        dateTimeOriginal: String? = null,
        offsetTimeOriginal: String? = null,
    ): File {
        dir.mkdirs()
        val file = File(dir, name)
        val bitmap = displayBitmap(width, height)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()

        val exif = ExifInterface(file)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
        if (withGpsAndDevice) {
            exif.setLatLong(52.5200, 13.4050)
            exif.setAttribute(ExifInterface.TAG_MAKE, "TestMake")
            exif.setAttribute(ExifInterface.TAG_MODEL, "TestModel")
            exif.setAttribute(ExifInterface.TAG_BODY_SERIAL_NUMBER, "SN-123456")
        }
        dateTimeOriginal?.let {
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, it)
            exif.setAttribute(ExifInterface.TAG_DATETIME, it)
        }
        offsetTimeOriginal?.let { exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, it) }
        exif.saveAttributes()
        return file
    }

    /** White background, black digits, red marker in the top-left corner. */
    fun displayBitmap(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val marker = Paint().apply { color = Color.RED }
        canvas.drawRect(0f, 0f, width * MARKER_SIZE_FRACTION, height * MARKER_SIZE_FRACTION, marker)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = minOf(width, height) / 6f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("128 / 82 / 70", width / 2f, height / 2f, text)
        return bitmap
    }

    fun isRed(color: Int): Boolean = Color.red(color) > 180 && Color.green(color) < 90 && Color.blue(color) < 90
}

/** The success value, or a test failure naming the error (assertIs would hide it). */
fun <T> Result<T, PhotoError>.successOrFail(): T = when (this) {
    is Result.Success -> data
    is Result.Error -> kotlin.test.fail("expected success, got $error")
}
