package dev.bplog.app.domain

import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result

/**
 * Where export files go (research R14). URIs are plain strings so the domain stays free of
 * Android types. Nothing is sent anywhere: the user picks the save location or share target.
 */
interface ExportFileStore {
    /** Writes [content] as UTF-8 to a location the user chose (a document URI). */
    suspend fun save(targetUri: String, content: String): EmptyResult<DataError.Local>

    /** Writes a temporary file for sharing and returns a URI other apps can read. */
    suspend fun createShareFile(fileName: String, content: String): Result<String, DataError.Local>

    /** Removes temporary share files left from earlier exports. */
    suspend fun cleanOld()
}
