package dev.bplog.app.domain

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Cases P1–P10 of specs/005-splash-screen/contracts/splash-ui.md. */
class SplashPolicyTest {

    @Test
    fun p1_firstActivitySoonAfterProcessStartCountsFromTheProcessStart() {
        assertEquals(10_000L, SplashPolicy.origin(firstActivityInProcess = true, processStartMs = 10_000, activityCreatedMs = 10_300))
    }

    @Test
    fun p2_firstActivityLongAfterProcessStartCountsFromItsCreation() {
        assertEquals(12_000L, SplashPolicy.origin(firstActivityInProcess = true, processStartMs = 10_000, activityCreatedMs = 12_000))
    }

    @Test
    fun p3_laterActivityCountsFromItsCreation() {
        assertEquals(50_000L, SplashPolicy.origin(firstActivityInProcess = false, processStartMs = 10_000, activityCreatedMs = 50_000))
    }

    @Test
    fun p4_activityCreatedBeforeTheProcessStartUsesTheCreationTime() {
        assertEquals(9_000L, SplashPolicy.origin(firstActivityInProcess = true, processStartMs = 10_000, activityCreatedMs = 9_000))
    }

    @Test
    fun processOriginWindowEdgeIsInclusive() {
        assertEquals(0L, SplashPolicy.origin(true, processStartMs = 0, activityCreatedMs = SplashPolicy.PROCESS_ORIGIN_WINDOW_MS))
        assertEquals(1_751L, SplashPolicy.origin(true, processStartMs = 0, activityCreatedMs = 1_751))
    }

    @Test
    fun p5_readyEarlyWaitsForTheMinimum() {
        assertEquals(1_000L, SplashPolicy.hideAt(originMs = 0, readyAtMs = 300, nameShownAtMs = 0))
    }

    @Test
    fun p6_readyExactlyAtTheMinimum() {
        assertEquals(1_000L, SplashPolicy.hideAt(originMs = 0, readyAtMs = 1_000, nameShownAtMs = 0))
    }

    @Test
    fun p7_readyBetweenTheMinimumAndTheDeadline() {
        assertEquals(1_400L, SplashPolicy.hideAt(originMs = 0, readyAtMs = 1_400, nameShownAtMs = 0))
    }

    @Test
    fun p8_readyAfterTheDeadlineHidesAtTheDeadline() {
        assertEquals(1_750L, SplashPolicy.hideAt(originMs = 0, readyAtMs = 1_900, nameShownAtMs = 0))
    }

    @Test
    fun p9_neverReadyHidesAtTheDeadline() {
        assertEquals(1_750L, SplashPolicy.hideAt(originMs = 0, readyAtMs = null, nameShownAtMs = 0))
    }

    @Test
    fun hideAtIsRelativeToTheOrigin() {
        assertEquals(6_000L, SplashPolicy.hideAt(originMs = 5_000, readyAtMs = 5_200, nameShownAtMs = 5_000))
        assertEquals(6_750L, SplashPolicy.hideAt(originMs = 5_000, readyAtMs = null, nameShownAtMs = 5_000))
    }

    @Test
    fun p10_splashIsAlwaysGoneWithinTwoSeconds() {
        val readyTimes: List<Long?> = (0L..3_000L step 50).toList() + null
        val nameTimes: List<Long?> = (0L..3_000L step 250).toList() + null
        for (ready in readyTimes) for (name in nameTimes) {
            val hide = SplashPolicy.hideAt(originMs = 0, readyAtMs = ready, nameShownAtMs = name)
            assertTrue(hide >= SplashPolicy.MIN_VISIBLE_MS, "ready=$ready name=$name hides before the minimum")
            assertTrue(hide + SplashPolicy.FADE_OUT_MS <= 2_000, "ready=$ready name=$name is not gone by 2 s")
        }
    }

    @Test
    fun p11_nameShownLateStaysHalfASecond() {
        // Slow first frame: the overlay with the name appears 900 ms after the process start.
        assertEquals(1_400L, SplashPolicy.hideAt(originMs = 0, readyAtMs = 950, nameShownAtMs = 900))
    }

    @Test
    fun p12_nameMinimumNeverPassesTheDeadline() {
        assertEquals(1_750L, SplashPolicy.hideAt(originMs = 0, readyAtMs = 1_300, nameShownAtMs = 1_400))
    }

    @Test
    fun p13_nameNotShownYetWaitsForItUpToTheDeadline() {
        assertEquals(1_750L, SplashPolicy.hideAt(originMs = 0, readyAtMs = 300, nameShownAtMs = null))
    }

    @Test
    fun p14_nameShownEarlyDoesNotExtendTheMinimum() {
        assertEquals(1_000L, SplashPolicy.hideAt(originMs = 0, readyAtMs = 300, nameShownAtMs = 200))
    }
}
