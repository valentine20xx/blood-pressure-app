package dev.bplog.app.domain.report

import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result

/**
 * Turns [ReportContent] into a PDF file (specs/004-pdf-report contracts/domain-api.md). URIs are
 * plain strings so the domain stays free of Android types. Progress is pages drawn of the total.
 */
interface ReportExporter {
    /**
     * Writes the PDF to a document the user picked. If writing fails or the caller is
     * cancelled, the document is deleted so no partial file is left (FR-006).
     */
    suspend fun save(
        targetUri: String,
        content: ReportContent,
        onProgress: (page: Int, of: Int) -> Unit,
    ): EmptyResult<ReportError>

    /** Writes the PDF to the app's share folder and returns a URI other apps can read. */
    suspend fun createShareFile(
        fileName: String,
        content: ReportContent,
        onProgress: (page: Int, of: Int) -> Unit,
    ): Result<String, ReportError>

    /** Removes reports left in the share folder (FR-021). */
    suspend fun cleanOld()
}
