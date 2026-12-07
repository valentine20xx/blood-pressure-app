package dev.bplog.app.ui.splash

import androidx.lifecycle.SavedStateHandle
import dev.bplog.app.fakes.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Cases V1–V7 of specs/005-splash-screen/contracts/splash-ui.md, on virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class SplashViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val main = MainDispatcherRule(dispatcher)

    private fun TestScope.viewModel(
        handle: SavedStateHandle = SavedStateHandle(),
        animate: Boolean = true,
        restored: Boolean = false,
        nameAtStart: Boolean = true,
    ) = SplashViewModel(
        handle = handle,
        originMs = 0L,
        now = { testScheduler.currentTime },
        animate = animate,
        restored = restored,
    ).also {
        // The overlay's first frame shows the name at once unless a test says otherwise.
        if (nameAtStart) it.onAction(SplashAction.NameShown)
        runCurrent()
    }

    /** Advances virtual time to [timeMs] since the start of the test. */
    private fun TestScope.at(timeMs: Long) {
        advanceTimeBy(timeMs - testScheduler.currentTime)
        runCurrent()
    }

    private val SplashViewModel.phase get() = state.value.phase

    @Test
    fun v1_readyEarlyShowsForOneSecondThenFades() = runTest(dispatcher) {
        val vm = viewModel()
        assertEquals(SplashPhase.Showing, vm.phase)
        at(300)
        vm.onAction(SplashAction.ContentReady)
        at(999)
        assertEquals(SplashPhase.Showing, vm.phase)
        at(1_000)
        assertEquals(SplashPhase.Hiding, vm.phase)
        at(1_249)
        assertEquals(SplashPhase.Hiding, vm.phase)
        at(1_250)
        assertEquals(SplashPhase.Gone, vm.phase)
    }

    @Test
    fun v2_neverReadyHidesAtTheDeadline() = runTest(dispatcher) {
        val vm = viewModel()
        at(1_749)
        assertEquals(SplashPhase.Showing, vm.phase)
        at(1_750)
        assertEquals(SplashPhase.Hiding, vm.phase)
        at(2_000)
        assertEquals(SplashPhase.Gone, vm.phase)
    }

    @Test
    fun readyBetweenMinimumAndDeadlineHidesAtOnce() = runTest(dispatcher) {
        val vm = viewModel()
        at(1_400)
        assertEquals(SplashPhase.Showing, vm.phase)
        vm.onAction(SplashAction.ContentReady)
        runCurrent()
        assertEquals(SplashPhase.Hiding, vm.phase)
        at(1_650)
        assertEquals(SplashPhase.Gone, vm.phase)
    }

    @Test
    fun v3_onlyTheFirstReadyCounts() = runTest(dispatcher) {
        val vm = viewModel()
        at(300)
        vm.onAction(SplashAction.ContentReady)
        at(900)
        vm.onAction(SplashAction.ContentReady)
        at(1_000)
        assertEquals(SplashPhase.Hiding, vm.phase)
        at(1_250)
        assertEquals(SplashPhase.Gone, vm.phase)
        vm.onAction(SplashAction.ContentReady)
        at(5_000)
        assertEquals(SplashPhase.Gone, vm.phase)
    }

    @Test
    fun v4_animationsOffSkipTheFade() = runTest(dispatcher) {
        val vm = viewModel(animate = false)
        val phases = mutableListOf<SplashPhase>()
        at(300)
        vm.onAction(SplashAction.ContentReady)
        while (testScheduler.currentTime < 2_000) {
            phases += vm.phase
            at(testScheduler.currentTime + 10)
        }
        assertTrue(SplashPhase.Hiding !in phases, "Hiding was shown with animations off")
        assertEquals(false, vm.state.value.animate)
        assertEquals(SplashPhase.Gone, vm.phase)
    }

    @Test
    fun v4_animationsOffGoneExactlyAtHideTime() = runTest(dispatcher) {
        val vm = viewModel(animate = false)
        vm.onAction(SplashAction.ContentReady)
        at(999)
        assertEquals(SplashPhase.Showing, vm.phase)
        at(1_000)
        assertEquals(SplashPhase.Gone, vm.phase)
    }

    @Test
    fun v5_restoredActivityStartsGone() = runTest(dispatcher) {
        assertEquals(SplashPhase.Gone, viewModel(restored = true).phase)
    }

    @Test
    fun v5_savedDoneFlagStartsGone() = runTest(dispatcher) {
        val handle = SavedStateHandle(mapOf(SplashViewModel.KEY_DONE to true))
        assertEquals(SplashPhase.Gone, viewModel(handle = handle).phase)
    }

    @Test
    fun v6_sameViewModelAfterAConfigurationChangeDoesNotRestart() = runTest(dispatcher) {
        val vm = viewModel()
        at(500)
        // A configuration change keeps the ViewModel; the recreated activity sends its
        // icon bounds and the History screen reports ready again.
        vm.onAction(SplashAction.IconBoundsKnown(null))
        vm.onAction(SplashAction.ContentReady)
        at(999)
        assertEquals(SplashPhase.Showing, vm.phase)
        at(1_000)
        assertEquals(SplashPhase.Hiding, vm.phase)
        at(1_250)
        assertEquals(SplashPhase.Gone, vm.phase)
    }

    @Test
    fun v7_goneWritesTheDoneFlag() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val vm = viewModel(handle = handle)
        assertNull(handle.get<Boolean>(SplashViewModel.KEY_DONE))
        at(2_000)
        assertEquals(SplashPhase.Gone, vm.phase)
        assertEquals(true, handle.get<Boolean>(SplashViewModel.KEY_DONE))
    }

    @Test
    fun iconBoundsAndNameAreStored() = runTest(dispatcher) {
        val vm = viewModel()
        val bounds = IconBounds(left = 10f, top = 20f, width = 300f, height = 300f)
        vm.onAction(SplashAction.IconBoundsKnown(bounds))
        vm.onAction(SplashAction.NameShown)
        runCurrent()
        assertEquals(bounds, vm.state.value.iconBounds)
        assertEquals(true, vm.state.value.nameVisible)
    }

    @Test
    fun nameShownLateKeepsTheSplashHalfASecondLonger() = runTest(dispatcher) {
        val vm = viewModel(nameAtStart = false)
        at(900)
        vm.onAction(SplashAction.NameShown)
        vm.onAction(SplashAction.ContentReady)
        at(1_399)
        assertEquals(SplashPhase.Showing, vm.phase)
        at(1_400)
        assertEquals(SplashPhase.Hiding, vm.phase)
        at(1_650)
        assertEquals(SplashPhase.Gone, vm.phase)
    }

    @Test
    fun nameNeverShownHidesAtTheDeadline() = runTest(dispatcher) {
        val vm = viewModel(nameAtStart = false)
        vm.onAction(SplashAction.ContentReady)
        at(1_749)
        assertEquals(SplashPhase.Showing, vm.phase)
        at(1_750)
        assertEquals(SplashPhase.Hiding, vm.phase)
    }
}
