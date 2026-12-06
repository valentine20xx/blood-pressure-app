package dev.bplog.app.fakes

import dev.bplog.app.domain.report.ReportContent
import dev.bplog.app.domain.report.ReportError
import dev.bplog.app.domain.report.ReportExporter
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred

class FakeReportExporter : ReportExporter {
    /** Content written by [save], by target URI. */
    val saved = mutableMapOf<String, ReportContent>()

    /** Share files created, by file name. */
    val shareFiles = mutableMapOf<String, ReportContent>()

    /** Targets whose partial document was deleted after a cancel. */
    val deleted = mutableListOf<String>()
    var cleanCalls = 0
    var error: ReportError? = null

    /** Pages reported through onProgress before finishing. */
    var pages = 3

    /** Runs after each progress report, so tests can look at the state in between. */
    var afterProgress: suspend (page: Int, of: Int) -> Unit = { _, _ -> }

    /** When set, writing waits here until completed (or cancelled). */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun save(
        targetUri: String,
        content: ReportContent,
        onProgress: (page: Int, of: Int) -> Unit,
    ): EmptyResult<ReportError> {
        try {
            write(onProgress)
        } catch (e: CancellationException) {
            deleted += targetUri
            throw e
        }
        error?.let { return Result.Error(it) }
        saved[targetUri] = content
        return Result.Success(Unit)
    }

    override suspend fun createShareFile(
        fileName: String,
        content: ReportContent,
        onProgress: (page: Int, of: Int) -> Unit,
    ): Result<String, ReportError> {
        write(onProgress)
        error?.let { return Result.Error(it) }
        shareFiles[fileName] = content
        return Result.Success("content://test/report/$fileName")
    }

    private suspend fun write(onProgress: (Int, Int) -> Unit) {
        for (page in 1..pages) {
            onProgress(page, pages)
            afterProgress(page, pages)
        }
        gate?.await()
    }

    override suspend fun cleanOld() {
        cleanCalls++
    }
}
