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

    fun summarize(readings: List<Reading>, period: Period, now: Instant): ReadingSummary {
        val selected = inPeriod(readings, period, now)
        if (selected.isEmpty()) return ReadingSummary.EMPTY

        val pulses = selected.mapNotNull { it.pulse }
        val counts = selected
            .groupingBy { EshClassifier.classify(it.systolic, it.diastolic) }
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
        )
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
