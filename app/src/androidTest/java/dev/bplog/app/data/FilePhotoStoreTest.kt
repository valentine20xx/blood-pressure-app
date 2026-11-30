package dev.bplog.app.data

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.data.photo.FilePhotoStore
import dev.bplog.app.domain.ImportedPhoto
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.util.Result
import dev.bplog.app.photo.TestImages
import dev.bplog.app.photo.successOrFail
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** specs/002-reading-photo research P4, P9; data-model.md "Reading photo". */
@RunWith(AndroidJUnit4::class)
class FilePhotoStoreTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val photos = File(context.cacheDir, "file-photo-store-test/photos")
    private val sources = File(context.cacheDir, "file-photo-store-test/sources")
    private lateinit var store: FilePhotoStore

    @Before
    fun setUp() {
        photos.parentFile!!.deleteRecursively()
        store = FilePhotoStore(context, photos)
    }

    @After
    fun tearDown() {
        photos.parentFile!!.deleteRecursively()
    }

    private fun newName() = "${UUID.randomUUID()}.jpg"

    @Test
    fun importWritesOneUuidJpegAndReturnsTheSourceCaptureTime() = runTest {
        val source = TestImages.jpeg(sources, dateTimeOriginal = "2026:11:29 08:15:00", offsetTimeOriginal = "+02:00")

        val imported = store.import(Uri.fromFile(source).toString()).successOrFail()

        assertEquals(listOf(imported.photo.fileName), photos.list()!!.toList())
        assertEquals(PhotoRef.parse(imported.photo.fileName), imported.photo)
        assertEquals("2026:11:29 08:15:00", imported.exifDateTime)
        assertEquals("+02:00", imported.exifOffset)
        assertTrue(source.exists(), "the source is never changed or removed")
    }

    @Test
    fun deleteRemovesTheFile() = runTest {
        val source = TestImages.jpeg(sources)
        val photo = store.import(Uri.fromFile(source).toString()).successOrFail().photo

        store.delete(photo)

        assertFalse(File(photos, photo.fileName).exists())
        store.delete(photo) // deleting twice is harmless
    }

    @Test
    fun deleteOrphansKeepsReferencedAndRecentFiles() = runTest {
        photos.mkdirs()
        val cutoff = Instant.now().minusSeconds(24 * 3600)
        val old = cutoff.minusSeconds(3600).toEpochMilli()
        val referencedOld = File(photos, newName()).apply { writeText("a"); setLastModified(old) }
        val orphanOld = File(photos, newName()).apply { writeText("b"); setLastModified(old) }
        val orphanRecent = File(photos, newName()).apply { writeText("c") } // a draft in progress
        val leftoverTemp = File(photos, "x.tmp").apply { writeText("d"); setLastModified(old) }

        store.deleteOrphans(keep = setOf(PhotoRef(referencedOld.name)), olderThan = cutoff)

        assertTrue(referencedOld.exists())
        assertFalse(orphanOld.exists())
        assertTrue(orphanRecent.exists())
        assertFalse(leftoverTemp.exists())
    }

    @Test
    fun filesAreAlwaysInsideThePhotoFolder() {
        val ref = PhotoRef(newName())
        assertEquals(photos.canonicalFile, store.fileFor(ref).canonicalFile.parentFile)
    }
}
