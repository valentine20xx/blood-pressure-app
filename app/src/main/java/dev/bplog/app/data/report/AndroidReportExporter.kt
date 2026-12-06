package dev.bplog.app.data.report

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import dev.bplog.app.data.DeviceDataWiper
import dev.bplog.app.domain.report.ReportContent
import dev.bplog.app.domain.report.ReportError
import dev.bplog.app.domain.report.ReportExporter
import dev.bplog.app.domain.report.ReportPaginator
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * PDF reports on Android (specs/004-pdf-report research D10). "Save" streams to the Storage
 * Access Framework document the user picked, so no storage permission is needed, and deletes
 * it again if writing fails or is cancelled (FR-006). "Share" writes to cacheDir/report and
 * hands out a FileProvider URI; that folder is emptied by [cleanOld] and "Delete all data".
 */
class AndroidReportExporter(
    context: Context,
    private val renderer: PdfReportRenderer = PdfReportRenderer(),
) : ReportExporter {

    private val appContext = context.applicationContext
    private val resolver: ContentResolver get() = appContext.contentResolver
    private val shareDir get() = File(appContext.cacheDir, DeviceDataWiper.REPORT_SHARE_DIR)
    private val authority get() = "${appContext.packageName}.fileprovider"

    override suspend fun save(
        targetUri: String,
        content: ReportContent,
        onProgress: (page: Int, of: Int) -> Unit,
    ): EmptyResult<ReportError> = withContext(Dispatchers.IO) {
        val uri = targetUri.toUri()
        try {
            val document = ReportPaginator(renderer.measurer).paginate(content)
            val out = resolver.openOutputStream(uri, "wt") ?: return@withContext Result.Error(ReportError.UNKNOWN)
            out.use { renderer.render(document, it, onProgress) }
            Result.Success(Unit)
        } catch (e: CancellationException) {
            deleteDocument(uri)
            throw e
        } catch (e: IOException) {
            deleteDocument(uri)
            Result.Error(e.toReportError())
        } catch (e: SecurityException) {
            deleteDocument(uri)
            Result.Error(ReportError.UNKNOWN)
        }
    }

    override suspend fun createShareFile(
        fileName: String,
        content: ReportContent,
        onProgress: (page: Int, of: Int) -> Unit,
    ): Result<String, ReportError> = withContext(Dispatchers.IO) {
        val file = File(shareDir, fileName)
        try {
            val document = ReportPaginator(renderer.measurer).paginate(content)
            shareDir.mkdirs()
            file.outputStream().use { renderer.render(document, it, onProgress) }
            Result.Success(FileProvider.getUriForFile(appContext, authority, file).toString())
        } catch (e: CancellationException) {
            file.delete()
            throw e
        } catch (e: IOException) {
            file.delete()
            Result.Error(e.toReportError())
        }
    }

    override suspend fun cleanOld() {
        withContext(Dispatchers.IO) { shareDir.deleteRecursively() }
    }

    private fun deleteDocument(uri: Uri) {
        try {
            if (uri.scheme == ContentResolver.SCHEME_FILE) {
                uri.path?.let { File(it).delete() }
            } else {
                DocumentsContract.deleteDocument(resolver, uri)
            }
        } catch (e: Exception) {
            // Best effort: the provider may not allow deleting; nothing else can be done here.
        }
    }

    private fun IOException.toReportError(): ReportError {
        val text = generateSequence<Throwable>(this) { it.cause }.joinToString { it.message.orEmpty() }
        return if ("ENOSPC" in text || "No space" in text) ReportError.DISK_FULL else ReportError.UNKNOWN
    }
}
