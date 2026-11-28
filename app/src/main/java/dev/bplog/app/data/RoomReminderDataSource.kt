package dev.bplog.app.data

import dev.bplog.app.data.db.ReminderDao
import dev.bplog.app.data.db.toReminder
import dev.bplog.app.data.db.toReminderEntity
import dev.bplog.app.domain.ReminderLocalDataSource
import dev.bplog.app.domain.model.Reminder
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result
import dev.bplog.app.domain.util.asEmptyResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [ReminderLocalDataSource] backed by Room. */
class RoomReminderDataSource(private val dao: ReminderDao) : ReminderLocalDataSource {

    override fun observeAll(): Flow<List<Reminder>> = dao.observeAll().map { list -> list.map { it.toReminder() } }

    override suspend fun get(id: Long): Result<Reminder, DataError.Local> =
        when (val result = safeDbCall { dao.getById(id) }) {
            is Result.Success -> result.data?.let { Result.Success(it.toReminder()) } ?: Result.Error(DataError.Local.NOT_FOUND)
            is Result.Error -> result
        }

    override suspend fun getAll(): Result<List<Reminder>, DataError.Local> =
        safeDbCall { dao.getAll().map { it.toReminder() } }

    override suspend fun getEnabled(): Result<List<Reminder>, DataError.Local> =
        safeDbCall { dao.getEnabled().map { it.toReminder() } }

    override suspend fun add(reminder: Reminder): Result<Long, DataError.Local> =
        safeDbCall { dao.insert(reminder.copy(id = 0).toReminderEntity()) }

    override suspend fun update(reminder: Reminder): EmptyResult<DataError.Local> =
        safeDbCall { dao.update(reminder.toReminderEntity()) }.asEmptyResult()

    override suspend fun delete(reminder: Reminder): EmptyResult<DataError.Local> =
        safeDbCall { dao.delete(reminder.toReminderEntity()) }.asEmptyResult()
}
