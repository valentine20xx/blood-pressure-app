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
    /**
     * Readings in the period left out because they lack systolic or diastolic (photo readings,
     * specs/002-reading-photo data-model.md "ReadingSummary"). [count] and everything above cover
     * complete readings only.
     */
    val excludedCount: Int = 0,
) {
    val enoughForTrend: Boolean get() = count >= 2

    companion object {
        val EMPTY = ReadingSummary(0, null, null, null, null, null, null, null, emptyMap())
    }
}
