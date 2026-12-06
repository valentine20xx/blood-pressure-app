package dev.bplog.app.domain

import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.Period
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.model.ReadingSummary
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** research R9, data-model.md "ReadingSummary", contracts/domain-api.md required cases. */
class ReadingStatsTest {

    private val now = Instant.parse("2026-11-28T08:30:00Z")
    private var nextId = 1L

    private fun reading(systolic: Int, diastolic: Int, pulse: Int? = null, ago: Duration = Duration.ofHours(1)) =
        Reading(
            id = nextId++, systolic = systolic, diastolic = diastolic, pulse = pulse,
            measuredAt = now.minus(ago), zoneId = ZoneId.of("Europe/Berlin"),
            arm = null, position = null, note = null, createdAt = now, updatedAt = now,
        )

    private fun summarize(readings: List<Reading>, period: Period = Period.LAST_7_DAYS) =
        ReadingStats.summarize(readings, period, now)

    @Test
    fun specExampleAveragesTo130Over85() {
        val s = summarize(listOf(reading(120, 80), reading(130, 85), reading(140, 90)))
        assertEquals(3, s.count)
        assertEquals(130, s.avgSystolic)
        assertEquals(85, s.avgDiastolic)
        assertTrue(s.enoughForTrend)
    }

    @Test
    fun averagesRoundHalfUp() {
        assertEquals(121, summarize(listOf(reading(120, 80), reading(121, 81))).avgSystolic) // 120.5
        assertEquals(81, summarize(listOf(reading(120, 80), reading(121, 81))).avgDiastolic) // 80.5
        assertEquals(121, summarize(listOf(reading(120, 80), reading(121, 80), reading(121, 80))).avgSystolic) // 120.67
        assertEquals(120, summarize(listOf(reading(120, 80), reading(120, 80), reading(121, 80))).avgSystolic) // 120.33
    }

    @Test
    fun pulseAverageUsesOnlyReadingsWithAPulse() {
        val s = summarize(listOf(reading(120, 80, pulse = 60), reading(122, 80, pulse = 71), reading(124, 80)))
        assertEquals(66, s.avgPulse) // 65.5 rounds up
    }

    @Test
    fun pulseAverageIsNullWithoutPulseValues() {
        assertNull(summarize(listOf(reading(120, 80), reading(125, 82))).avgPulse)
    }

    @Test
    fun readingExactlyOnThePeriodEdgeIsIncluded() {
        val onEdge = reading(150, 95, ago = Duration.ofDays(7))
        val justOutside = reading(160, 100, ago = Duration.ofDays(7).plusSeconds(1))
        val s = summarize(listOf(onEdge, justOutside))
        assertEquals(1, s.count)
        assertEquals(150, s.avgSystolic)
    }

    @Test
    fun periodsSelectTheRightReadings() {
        val readings = listOf(
            reading(120, 80, ago = Duration.ofDays(1)),
            reading(121, 80, ago = Duration.ofDays(20)),
            reading(122, 80, ago = Duration.ofDays(60)),
            reading(123, 80, ago = Duration.ofDays(400)),
        )
        assertEquals(1, summarize(readings, Period.LAST_7_DAYS).count)
        assertEquals(2, summarize(readings, Period.LAST_30_DAYS).count)
        assertEquals(3, summarize(readings, Period.LAST_90_DAYS).count)
        assertEquals(4, summarize(readings, Period.ALL_TIME).count)
    }

    @Test
    fun noReadings() {
        val s = summarize(emptyList())
        assertEquals(0, s.count)
        assertNull(s.avgSystolic)
        assertNull(s.avgDiastolic)
        assertNull(s.avgPulse)
        assertNull(s.minSystolic)
        assertNull(s.maxDiastolic)
        assertTrue(s.categoryCounts.isEmpty())
        assertFalse(s.enoughForTrend)
    }

    @Test
    fun oneReadingIsNotEnoughForATrend() {
        val s = summarize(listOf(reading(118, 76)))
        assertEquals(1, s.count)
        assertEquals(118, s.avgSystolic)
        assertFalse(s.enoughForTrend)
    }

    @Test
    fun minAndMax() {
        val s = summarize(listOf(reading(118, 76), reading(142, 92), reading(130, 70)))
        assertEquals(118, s.minSystolic)
        assertEquals(142, s.maxSystolic)
        assertEquals(70, s.minDiastolic)
        assertEquals(92, s.maxDiastolic)
    }

    @Test
    fun categoryCountsAreOrderedBySeverityAndIshGradesAreSeparate() {
        val s = summarize(
            listOf(
                reading(165, 85), // ISH grade 2
                reading(118, 76), // optimal
                reading(145, 80), // ISH grade 1
                reading(117, 75), // optimal
                reading(150, 95), // grade 1
            ),
        )
        assertEquals(
            listOf(
                BpCategory.Optimal to 2,
                BpCategory.Grade1 to 1,
                BpCategory.IsolatedSystolic(1) to 1,
                BpCategory.IsolatedSystolic(2) to 1,
            ),
            s.categoryCounts.toList(),
        )
    }

    @Test
    fun inPeriodReturnsReadingsOldestFirst() {
        val newer = reading(120, 80, ago = Duration.ofHours(1))
        val older = reading(130, 85, ago = Duration.ofDays(2))
        assertEquals(listOf(older, newer), ReadingStats.inPeriod(listOf(newer, older), Period.LAST_7_DAYS, now))
    }

    // Feature 002: only complete readings count (data-model.md ReadingSummary.count,
    // ReadingSummary.excludedCount; research P7).

    private fun incomplete(systolic: Int? = null, pulse: Int? = null, ago: Duration = Duration.ofHours(1)) =
        reading(120, 80, pulse, ago).copy(systolic = systolic, diastolic = null, photo = PhotoRef("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg"))

    @Test
    fun photoOnlyReadingsAreLeftOutAndCounted() {
        val s = summarize(listOf(reading(120, 80), reading(140, 90), incomplete()))
        assertEquals(2, s.count)
        assertEquals(130, s.avgSystolic)
        assertEquals(85, s.avgDiastolic)
        assertEquals(1, s.excludedCount)
        assertEquals(2, s.categoryCounts.values.sum())
    }

    @Test
    fun onlyIncompleteReadingsGiveNoAveragesButAnExcludedCount() {
        val s = summarize(listOf(incomplete(), incomplete(systolic = 131)))
        assertEquals(0, s.count)
        assertNull(s.avgSystolic)
        assertNull(s.avgDiastolic)
        assertEquals(2, s.excludedCount)
        assertTrue(s.categoryCounts.isEmpty())
        assertFalse(s.enoughForTrend)
    }

    @Test
    fun incompleteReadingsDontCountTowardsATrend() {
        val s = summarize(listOf(reading(120, 80), incomplete(), incomplete()))
        assertEquals(1, s.count)
        assertFalse(s.enoughForTrend)
    }

    @Test
    fun pulseOfAnIncompleteReadingIsIgnored() {
        val s = summarize(listOf(reading(120, 80, pulse = 60), incomplete(pulse = 100)))
        assertEquals(60, s.avgPulse)
    }

    @Test
    fun excludedCountOnlyCoversThePeriod() {
        val s = summarize(listOf(reading(120, 80), incomplete(), incomplete(ago = Duration.ofDays(20))))
        assertEquals(1, s.excludedCount)
    }

    @Test
    fun emptySummaryExcludesNothing() = assertEquals(0, ReadingSummary.EMPTY.excludedCount)

    // specs/004-pdf-report research D4: the report uses the same calculation without a period.

    @Test
    fun listOverloadMatchesThePeriodOverloadForTheSameReadings() {
        val readings = listOf(
            reading(120, 80, pulse = 60), reading(130, 85), reading(140, 90, pulse = 70),
            reading(150, 85, ago = Duration.ofDays(3)), incomplete(),
        )
        assertEquals(summarize(readings, Period.ALL_TIME), ReadingStats.summarize(readings))
    }

    @Test
    fun listOverloadUsesEveryReadingGivenWhateverItsAge() {
        val s = ReadingStats.summarize(listOf(reading(120, 80, ago = Duration.ofDays(400)), reading(140, 90)))
        assertEquals(2, s.count)
        assertEquals(130, s.avgSystolic)
    }

    @Test
    fun listOverloadCountsPhotoOnlyReadingsAsExcluded() {
        val s = ReadingStats.summarize(listOf(reading(120, 80), incomplete(), incomplete()))
        assertEquals(1, s.count)
        assertEquals(2, s.excludedCount)
    }
}
