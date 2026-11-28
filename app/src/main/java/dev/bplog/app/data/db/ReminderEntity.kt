package dev.bplog.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Table `reminders`. Part of schema version 1 so that adding reminders (user story 5) needs no
 * migration. [daysOfWeek] is a bit mask: Monday = bit 0 … Sunday = bit 6 (data-model.md).
 */
@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val daysOfWeek: Int,
    val enabled: Boolean,
)
