package dev.bplog.app.domain

import dev.bplog.app.domain.model.ExportRequest
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Readings stored on the device. Failures are returned as [DataError.Local], never thrown. */
interface ReadingLocalDataSource {
    /** All readings, newest first. */
    fun observeAll(): Flow<List<Reading>>

    suspend fun get(id: Long): Result<Reading, DataError.Local>

    /** Saves a new reading and returns its id. */
    suspend fun add(reading: Reading): Result<Long, DataError.Local>

    suspend fun update(reading: Reading): EmptyResult<DataError.Local>

    suspend fun delete(reading: Reading): EmptyResult<DataError.Local>

    /** Puts a deleted reading back with the same id and values (undo, research R11). */
    suspend fun restore(reading: Reading): EmptyResult<DataError.Local>

    /** Readings with measuredAt in [from]..[to] inclusive, oldest first. */
    suspend fun readingsBetween(from: Instant, to: Instant): Result<List<Reading>, DataError.Local>

    /** Readings whose local date, in their own zone, falls in the request's range; oldest first. */
    suspend fun readingsForExport(request: ExportRequest): Result<List<Reading>, DataError.Local>

    /** Every photo a stored reading uses (orphan sweep, specs/002-reading-photo research P9). */
    suspend fun photoRefs(): Result<Set<PhotoRef>, DataError.Local>
}
