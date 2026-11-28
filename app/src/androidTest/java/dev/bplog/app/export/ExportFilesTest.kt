package dev.bplog.app.export

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** research R14: save through a chosen URI, share through a FileProvider file in cacheDir/exports. */
@RunWith(AndroidJUnit4::class)
class ExportFilesTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = AndroidExportFileStore(context)
    private val csv = "\uFEFFmeasured_at,time_zone\r\n2026-11-28T07:42:00+01:00,Europe/Berlin\r\n"

    @Test
    fun saveWritesExactlyTheUtf8Bytes() = runTest {
        val target = File(context.cacheDir, "save-test.csv").apply { delete() }

        assertIs<Result.Success<Unit>>(store.save(Uri.fromFile(target).toString(), csv))

        val bytes = target.readBytes()
        assertContentEquals(csv.toByteArray(Charsets.UTF_8), bytes)
        assertContentEquals(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()), bytes.copyOfRange(0, 3))
        target.delete()
    }

    @Test
    fun shareFileIsInExportsAndReadableThroughTheFileProvider() = runTest {
        val result = store.createShareFile("bp-log_2026-10-29_2026-11-28.csv", csv)

        val uri = Uri.parse(assertIs<Result.Success<String>>(result).data)
        assertEquals("content", uri.scheme)
        assertEquals("dev.bplog.app.fileprovider", uri.authority)
        assertTrue(File(context.cacheDir, "exports/bp-log_2026-10-29_2026-11-28.csv").exists())
        val read = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        assertEquals(csv, read.toString(Charsets.UTF_8))
    }

    @Test
    fun cleanOldRemovesShareFiles() = runTest {
        store.createShareFile("old.csv", csv)
        store.cleanOld()
        assertFalse(File(context.cacheDir, "exports/old.csv").exists())
    }
}
