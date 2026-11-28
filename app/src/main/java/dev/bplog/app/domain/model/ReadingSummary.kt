package dev.bplog.app.domain.model

/** Result of [dev.bplog.app.domain.ReadingStats.summarize] (data-model.md "ReadingSummary"). */
data class ReadingSummary(
    val count: Int,
    val avgSystolic: Int?,
    val avgDiastolic: Int?,
    /** Average over readings that have a pulse; null if none do. */
    val avgPulse: Int?,
    val minSystolic: Int?,
    val maxSystolic: Int?,
    val minDiastolic: Int?,
    val maxDiastolic: Int?,
    /** Readings per category, ordered from lowest to highest severity. */
    val categoryCounts: Map<BpCategory, Int>,
) {
    val enoughForTrend: Boolean get() = count >= 2

    companion object {
        val EMPTY = ReadingSummary(0, null, null, null, null, null, null, null, emptyMap())
    }
}
