package dev.bplog.app.domain

import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult

/** "Delete all data" (FR-010): removes every reading, reminder and leftover file. */
interface DataWiper {
    suspend fun wipeAll(): EmptyResult<DataError.Local>
}
