package dev.bplog.app.fakes

import dev.bplog.app.domain.ExportFileStore
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result

class FakeExportFileStore : ExportFileStore {
    /** Content written by [save], by target URI. */
    val saved = mutableMapOf<String, String>()

    /** Share files created, by file name. */
    val shareFiles = mutableMapOf<String, String>()
    var cleanCalls = 0
    var error: DataError.Local? = null

    override suspend fun save(targetUri: String, content: String): EmptyResult<DataError.Local> {
        error?.let { return Result.Error(it) }
        saved[targetUri] = content
        return Result.Success(Unit)
    }

    override suspend fun createShareFile(fileName: String, content: String): Result<String, DataError.Local> {
        error?.let { return Result.Error(it) }
        shareFiles[fileName] = content
        return Result.Success("content://test/exports/$fileName")
    }

    override suspend fun cleanOld() {
        cleanCalls++
    }
}
