package dev.bplog.app.data

import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteFullException
import dev.bplog.app.data.db.ReadingDao
import dev.bplog.app.data.db.toReading
import dev.bplog.app.data.db.toReadingEntity
import dev.bplog.app.domain.ReadingLocalDataSource
import dev.bplog.app.domain.model.ExportRequest
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

/** [ReadingLocalDataSource] backed by Room. Database exceptions become [DataError.Local]. */
class RoomReadingDataSource(private val dao: ReadingDao) : ReadingLocalDataSource {

    override fun observeAll(): Flow<List<Reading>> =
        dao.observeAll().map { list -> list.map { it.toReading() } }

    override suspend fun get(id: Long): Result<Reading, DataError.Local> = safeDbCall {
        dao.getById(id)?.toReading()
    }.let { result ->
        when (result) {
            is Result.Success -> result.data?.let { Result.Success(it) } ?: Result.Error(DataError.Local.NOT_FOUND)
            is Result.Error -> result
        }
    }

    override suspend fun add(reading: Reading): Result<Long, DataError.Local> =
        safeDbCall { dao.insert(reading.copy(id = 0).toReadingEntity()) }

    override suspend fun update(reading: Reading): EmptyResult<DataError.Local> =
        safeDbCall { dao.update(reading.toReadingEntity()) }.toEmpty()

    override suspend fun delete(reading: Reading): EmptyResult<DataError.Local> =
        safeDbCall { dao.delete(reading.toReadingEntity()) }.toEmpty()

    override suspend fun restore(reading: Reading): EmptyResult<DataError.Local> =
        safeDbCall { dao.insertWithId(reading.toReadingEntity()) }

    override suspend fun readingsBetween(from: Instant, to: Instant): Result<List<Reading>, DataError.Local> =
        safeDbCall { dao.getBetween(from.toEpochMilli(), to.toEpochMilli()).map { it.toReading() } }

    override suspend fun readingsForExport(request: ExportRequest): Result<List<Reading>, DataError.Local> {
        // Local dates span UTC ±14 h, so query a widened instant range, then match each reading
        // by its own local date.
        val from = request.from.atStartOfDay(ZoneOffset.UTC).toInstant().minus(MAX_ZONE_OFFSET)
        val to = request.to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().plus(MAX_ZONE_OFFSET)
        return when (val result = readingsBetween(from, to)) {
            is Result.Success -> Result.Success(result.data.filter(request::contains))
            is Result.Error -> result
        }
    }

    override suspend fun photoRefs(): Result<Set<PhotoRef>, DataError.Local> =
        safeDbCall { dao.photoFileNames().mapNotNullTo(HashSet()) { PhotoRef.parse(it) } }

    private fun <T> Result<T, DataError.Local>.toEmpty(): EmptyResult<DataError.Local> = when (this) {
        is Result.Success -> Result.Success(Unit)
        is Result.Error -> this
    }
}

private val MAX_ZONE_OFFSET: Duration = Duration.ofHours(14)

/**
 * Runs a Room call and maps storage failures to typed errors (the data layer owns database
 * exceptions). A full disk surfaces as [DataError.Local.DISK_FULL] so the form can say so.
 */
internal suspend fun <T> safeDbCall(block: suspend () -> T): Result<T, DataError.Local> = try {
    Result.Success(block())
} catch (e: SQLiteFullException) {
    Result.Error(DataError.Local.DISK_FULL)
} catch (e: SQLiteException) {
    Result.Error(DataError.Local.UNKNOWN)
}
