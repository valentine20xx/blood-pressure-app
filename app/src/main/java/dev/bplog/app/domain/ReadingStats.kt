package dev.bplog.app.domain

import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.Period
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.model.ReadingSummary
import java.time.Instant

/** Averages and category counts for a period (spec FR-013, FR-015; research R9). */
object ReadingStats {

    /** Readings inside [period] relative to [now], oldest first. The period start is inclusive. */
    fun inPeriod(readings: List<Reading>, period: Period, now: Instant): List<Reading> {
        val start = period.length?.let { now.minus(it) }
        return readings
            .filter { start == null || !it.measuredAt.isBefore(start) }
            .sortedWith(compareBy<Reading> { it.measuredAt }.thenBy { it.id })
    }

    fun summarize(readings: List<Reading>, period: Period, now: Instant): ReadingSummary =
        summarize(inPeriod(readings, period, now))

    /**
     * Summary of exactly [readings], whatever their dates. The PDF report uses this so its
     * numbers always match the Summary screen (specs/004-pdf-report research D4).
     */
    fun summarize(readings: List<Reading>): ReadingSummary {
        // Only readings with both values count (constitution II, specs/002-reading-photo P7).
        val selected = readings.mapNotNull(::valuesOf)
        val excluded = readings.size - selected.size
        if (selected.isEmpty()) return ReadingSummary.EMPTY.copy(excludedCount = excluded)

        val pulses = selected.mapNotNull { it.pulse }
        val counts = selected
            .groupingBy { it.category }
            .eachCount()
            .toSortedMap(categoryOrder)

        return ReadingSummary(
            count = selected.size,
            avgSystolic = averageHalfUp(selected.map { it.systolic }),
            avgDiastolic = averageHalfUp(selected.map { it.diastolic }),
            avgPulse = pulses.takeIf { it.isNotEmpty() }?.let(::averageHalfUp),
            minSystolic = selected.minOf { it.systolic },
            maxSystolic = selected.maxOf { it.systolic },
            minDiastolic = selected.minOf { it.diastolic },
            maxDiastolic = selected.maxOf { it.diastolic },
            categoryCounts = LinkedHashMap(counts),
            excludedCount = excluded,
        )
    }

    /** A reading's values when it has both; null for photo readings without them. */
    private data class Values(val systolic: Int, val diastolic: Int, val pulse: Int?, val category: BpCategory)

    private fun valuesOf(r: Reading): Values? {
        val systolic = r.systolic ?: return null
        val diastolic = r.diastolic ?: return null
        return Values(systolic, diastolic, r.pulse, EshClassifier.classify(systolic, diastolic))
    }

    /** Whole-number average, rounded half up. Values are positive, so integer math is exact. */
    private fun averageHalfUp(values: List<Int>): Int {
        val sum = values.sumOf { it.toLong() }
        val n = values.size.toLong()
        return ((2 * sum + n) / (2 * n)).toInt()
    }

    /** By severity; at equal severity the combined grade comes before ISH; then by ISH grade. */
    private val categoryOrder = compareBy<BpCategory>(
        { it.severity },
        { if (it is BpCategory.IsolatedSystolic) 1 else 0 },
        { (it as? BpCategory.IsolatedSystolic)?.grade ?: 0 },
    )
}
