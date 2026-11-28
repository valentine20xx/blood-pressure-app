package dev.bplog.app.domain

import dev.bplog.app.domain.model.Reminder
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.flow.Flow

/** Reminders stored on the device. Failures are returned as [DataError.Local], never thrown. */
interface ReminderLocalDataSource {
    /** All reminders, by time of day. */
    fun observeAll(): Flow<List<Reminder>>

    suspend fun get(id: Long): Result<Reminder, DataError.Local>

    suspend fun getAll(): Result<List<Reminder>, DataError.Local>

    suspend fun getEnabled(): Result<List<Reminder>, DataError.Local>

    suspend fun add(reminder: Reminder): Result<Long, DataError.Local>

    suspend fun update(reminder: Reminder): EmptyResult<DataError.Local>

    suspend fun delete(reminder: Reminder): EmptyResult<DataError.Local>
}
