package dev.bplog.app.data

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.data.photo.PhotoProcessor
import dev.bplog.app.domain.PhotoError
import dev.bplog.app.domain.util.Result
import dev.bplog.app.photo.TestImages
import dev.bplog.app.photo.successOrFail
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** specs/002-reading-photo research P3; data-model.md "Reading photo" Format; FR-017. */
@RunWith(AndroidJUnit4::class)
class PhotoProcessorTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(context.cacheDir, "photo-processor-test")
    private val processor = PhotoProcessor(context.contentResolver)

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun size(file: File): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        return o.outWidth to o.outHeight
    }

    @Test
    fun rotatedLargePhotoBecomesUprightScaledAndHasNoMetadata() {
        // Stored landscape, shown portrait (rotate 90° clockwise): 3000×4000 upright.
        val source = TestImages.jpeg(
            dir, width = 4000, height = 3000, orientation = ExifInterface.ORIENTATION_ROTATE_90,
            dateTimeOriginal = "2026:11:29 08:15:00", offsetTimeOriginal = "+01:00",
        )
        val target = File(dir, "out.jpg")

        val result = processor.process(Uri.fromFile(source), target)

        val processed = result.successOrFail()
        assertEquals("2026:11:29 08:15:00", processed.exifDateTime)
        assertEquals("+01:00", processed.exifOffset)
        assertEquals(1536 to 2048, size(target))

        // The source's top-left marker ends up top-right after a 90° clockwise turn.
        val bitmap = BitmapFactory.decodeFile(target.path)
        assertTrue(TestImages.isRed(bitmap.getPixel(bitmap.width - 20, 20)), "marker should be top-right")
        assertTrue(!TestImages.isRed(bitmap.getPixel(20, 20)), "top-left should not be the marker")
        bitmap.recycle()

        val exif = ExifInterface(target)
        assertNull(exif.latLong)
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(exif.getAttribute(ExifInterface.TAG_MAKE))
        assertNull(exif.getAttribute(ExifInterface.TAG_MODEL))
        assertNull(exif.getAttribute(ExifInterface.TAG_BODY_SERIAL_NUMBER))
        assertNull(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals(
            ExifInterface.ORIENTATION_UNDEFINED,
            exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED),
        )
        assertTrue(target.length() < 1_000_000, "stored photo should stay under 1 MB, was ${target.length()}")
    }

    @Test
    fun smallPhotoIsNotUpscaled() {
        val source = TestImages.jpeg(dir, width = 1000, height = 800, withGpsAndDevice = false)
        val target = File(dir, "small.jpg")

        val processed = processor.process(Uri.fromFile(source), target).successOrFail()

        assertEquals(1000 to 800, size(target))
        assertNull(processed.exifDateTime)
        assertNull(processed.exifOffset)
    }

    @Test
    fun nonImageIsUnreadableAndWritesNothing() {
        dir.mkdirs()
        val source = File(dir, "notes.txt").apply { writeText("not an image") }
        val target = File(dir, "never.jpg")

        val result = processor.process(Uri.fromFile(source), target)

        assertEquals(PhotoError.Unreadable, assertIs<Result.Error<PhotoError>>(result).error)
        assertTrue(!target.exists())
    }
}
