package dev.bplog.app.domain.model

import dev.bplog.app.domain.util.Error
import java.time.LocalDate

/**
 * A date range to export (data-model.md "ExportRequest"). Both ends are inclusive. A reading is
 * included when its local date *in its own time zone* falls in the range, so a reading made at
 * 23:30 in Lisbon stays on that date after travelling.
 */
data class ExportRequest(val from: LocalDate, val to: LocalDate) {

    val isValid: Boolean get() = !from.isAfter(to)

    fun contains(reading: Reading): Boolean {
        val localDate = reading.measuredAt.atZone(reading.zoneId).toLocalDate()
        return !localDate.isBefore(from) && !localDate.isAfter(to)
    }
}

enum class ExportError : Error {
    INVALID_RANGE,
    NOTHING_TO_EXPORT,
}
