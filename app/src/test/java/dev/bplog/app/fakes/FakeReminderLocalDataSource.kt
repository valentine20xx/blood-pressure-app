package dev.bplog.app.fakes

import dev.bplog.app.domain.ReminderLocalDataSource
import dev.bplog.app.domain.model.Reminder
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeReminderLocalDataSource : ReminderLocalDataSource {
    private val reminders = MutableStateFlow<List<Reminder>>(emptyList())
    private var nextId = 1L

    val all: List<Reminder> get() = reminders.value

    override fun observeAll(): Flow<List<Reminder>> =
        reminders.map { list -> list.sortedWith(compareBy<Reminder> { it.hour }.thenBy { it.minute }.thenBy { it.id }) }

    override suspend fun get(id: Long): Result<Reminder, DataError.Local> =
        all.firstOrNull { it.id == id }?.let { Result.Success(it) } ?: Result.Error(DataError.Local.NOT_FOUND)

    override suspend fun getEnabled(): Result<List<Reminder>, DataError.Local> = Result.Success(all.filter { it.enabled })

    override suspend fun getAll(): Result<List<Reminder>, DataError.Local> = Result.Success(all)

    override suspend fun add(reminder: Reminder): Result<Long, DataError.Local> {
        val id = nextId++
        reminders.update { it + reminder.copy(id = id) }
        return Result.Success(id)
    }

    override suspend fun update(reminder: Reminder): EmptyResult<DataError.Local> {
        reminders.update { list -> list.map { if (it.id == reminder.id) reminder else it } }
        return Result.Success(Unit)
    }

    override suspend fun delete(reminder: Reminder): EmptyResult<DataError.Local> {
        reminders.update { list -> list.filterNot { it.id == reminder.id } }
        return Result.Success(Unit)
    }
}
