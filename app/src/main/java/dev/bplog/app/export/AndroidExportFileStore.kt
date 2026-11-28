package dev.bplog.app.export

import android.content.Context
import androidx.core.net.toUri
import androidx.core.content.FileProvider
import dev.bplog.app.data.DeviceDataWiper
import dev.bplog.app.domain.ExportFileStore
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Export files on Android (research R14). "Save" writes through the Storage Access Framework URI
 * the user picked, so no storage permission is needed. "Share" writes to cacheDir/exports and
 * hands out a FileProvider URI; those files are removed by [cleanOld] and by "Delete all data".
 */
class AndroidExportFileStore(context: Context) : ExportFileStore {

    private val appContext = context.applicationContext
    private val exportsDir get() = File(appContext.cacheDir, DeviceDataWiper.EXPORTS_DIR)
    private val authority get() = "${appContext.packageName}.fileprovider"

    override suspend fun save(targetUri: String, content: String): EmptyResult<DataError.Local> =
        withContext(Dispatchers.IO) {
            safeFileCall {
                val stream = appContext.contentResolver.openOutputStream(targetUri.toUri(), "wt")
                    ?: throw IOException("Can't open $targetUri")
                stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
            }
        }

    override suspend fun createShareFile(fileName: String, content: String): Result<String, DataError.Local> =
        withContext(Dispatchers.IO) {
            safeFileCall {
                exportsDir.mkdirs()
                val file = File(exportsDir, fileName)
                file.writeBytes(content.toByteArray(Charsets.UTF_8))
                FileProvider.getUriForFile(appContext, authority, file).toString()
            }
        }

    override suspend fun cleanOld() {
        withContext(Dispatchers.IO) { exportsDir.deleteRecursively() }
    }

    private inline fun <T> safeFileCall(block: () -> T): Result<T, DataError.Local> = try {
        Result.Success(block())
    } catch (e: IOException) {
        Result.Error(if (e.message?.contains("ENOSPC") == true) DataError.Local.DISK_FULL else DataError.Local.UNKNOWN)
    } catch (e: SecurityException) {
        Result.Error(DataError.Local.UNKNOWN)
    }
}
