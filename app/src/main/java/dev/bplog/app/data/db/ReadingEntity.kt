package dev.bplog.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Table `readings`. Columns and nullability: data-model.md "Reading". */
@Entity(
    tableName = "readings",
    indices = [Index(value = ["measuredAt"], name = "index_readings_measuredAt")],
)
data class ReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val systolic: Int,
    val diastolic: Int,
    val pulse: Int?,
    /** Epoch milliseconds, UTC instant. */
    val measuredAt: Long,
    /** IANA zone id at recording time, e.g. "Europe/Berlin". */
    val zoneId: String,
    /** Enum name of [dev.bplog.app.domain.model.Arm], or null. */
    val arm: String?,
    /** Enum name of [dev.bplog.app.domain.model.Position], or null. */
    val position: String?,
    val note: String?,
    val createdAt: Long,
    val updatedAt: Long,
)
