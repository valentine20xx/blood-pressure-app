package dev.bplog.app.fakes

import dev.bplog.app.domain.ReadingLocalDataSource
import dev.bplog.app.domain.model.ExportRequest
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant

/** In-memory [ReadingLocalDataSource] for ViewModel tests. */
class FakeReadingLocalDataSource : ReadingLocalDataSource {

    private val readings = MutableStateFlow<List<Reading>>(emptyList())
    private var nextId = 1L

    /** When set, writes fail as if storage were full. */
    var failWrites = false

    val all: List<Reading> get() = readings.value

    /** Test setup helper: adds a reading and returns it with its id. */
    suspend fun seed(reading: Reading): Reading {
        val id = (add(reading) as Result.Success).data
        return all.single { it.id == id }
    }

    override fun observeAll(): Flow<List<Reading>> =
        readings.map { list -> list.sortedWith(compareByDescending<Reading> { it.measuredAt }.thenByDescending { it.id }) }

    override suspend fun get(id: Long): Result<Reading, DataError.Local> =
        all.firstOrNull { it.id == id }?.let { Result.Success(it) } ?: Result.Error(DataError.Local.NOT_FOUND)

    override suspend fun add(reading: Reading): Result<Long, DataError.Local> {
        if (failWrites) return Result.Error(DataError.Local.DISK_FULL)
        val id = nextId++
        readings.update { it + reading.copy(id = id) }
        return Result.Success(id)
    }

    override suspend fun update(reading: Reading): EmptyResult<DataError.Local> {
        if (failWrites) return Result.Error(DataError.Local.DISK_FULL)
        readings.update { list -> list.map { if (it.id == reading.id) reading else it } }
        return Result.Success(Unit)
    }

    override suspend fun delete(reading: Reading): EmptyResult<DataError.Local> {
        readings.update { list -> list.filterNot { it.id == reading.id } }
        return Result.Success(Unit)
    }

    override suspend fun restore(reading: Reading): EmptyResult<DataError.Local> {
        check(all.none { it.id == reading.id }) { "id ${reading.id} already exists" }
        readings.update { it + reading }
        return Result.Success(Unit)
    }

    override suspend fun readingsBetween(from: Instant, to: Instant): Result<List<Reading>, DataError.Local> =
        Result.Success(all.filter { it.measuredAt in from..to }.sortedWith(compareBy<Reading> { it.measuredAt }.thenBy { it.id }))

    override suspend fun readingsForExport(request: ExportRequest): Result<List<Reading>, DataError.Local> =
        Result.Success(all.filter(request::contains).sortedWith(compareBy<Reading> { it.measuredAt }.thenBy { it.id }))

    override suspend fun photoRefs(): Result<Set<PhotoRef>, DataError.Local> =
        Result.Success(all.mapNotNullTo(HashSet()) { it.photo })
}
