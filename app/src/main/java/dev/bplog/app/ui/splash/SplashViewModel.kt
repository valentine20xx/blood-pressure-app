package dev.bplog.app.ui.splash

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bplog.app.domain.SplashPolicy
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Overlay drawn opaque, fading out, or removed (data-model.md "SplashState"). */
enum class SplashPhase { Showing, Hiding, Gone }

/** Where the system splash drew its whole icon drawable, in window pixels (research S3). */
data class IconBounds(val left: Float, val top: Float, val width: Float, val height: Float)

data class SplashState(
    val phase: SplashPhase,
    /** The name has started to fade in (set at the overlay's first frame). */
    val nameVisible: Boolean = false,
    /** False when the phone's animations are off: no fades. */
    val animate: Boolean = true,
    /** Null until known, or when the system splash gave none: the overlay centres the mark. */
    val iconBounds: IconBounds? = null,
)

sealed interface SplashAction {
    /** The first screen shows its content; only the first one counts. */
    data object ContentReady : SplashAction
    data class IconBoundsKnown(val bounds: IconBounds?) : SplashAction
    data object NameShown : SplashAction
}

/**
 * Activity-scoped state of the splash overlay (feature 005, research S8). It survives rotation,
 * so the splash continues instead of restarting, and it starts [SplashPhase.Gone] when the
 * activity is restored after process death or the splash already ended.
 *
 * @param originMs when the user first saw a splash, from [SplashPolicy.origin], on the [now] clock
 * @param now a monotonic clock in milliseconds
 */
class SplashViewModel(
    private val handle: SavedStateHandle,
    private val originMs: Long,
    private val now: () -> Long,
    animate: Boolean,
    restored: Boolean,
) : ViewModel() {

    private val done = restored || handle.get<Boolean>(KEY_DONE) == true

    private val _state = MutableStateFlow(
        SplashState(phase = if (done) SplashPhase.Gone else SplashPhase.Showing, animate = animate),
    )
    val state: StateFlow<SplashState> = _state.asStateFlow()

    private var readyAtMs: Long? = null
    private var nameShownAtMs: Long? = null
    private var hideJob: Job? = null

    init {
        if (!done) scheduleHide()
    }

    fun onAction(action: SplashAction) {
        when (action) {
            SplashAction.ContentReady -> if (readyAtMs == null && _state.value.phase == SplashPhase.Showing) {
                readyAtMs = now()
                scheduleHide()
            }
            is SplashAction.IconBoundsKnown -> _state.update { it.copy(iconBounds = action.bounds) }
            SplashAction.NameShown -> if (nameShownAtMs == null && _state.value.phase == SplashPhase.Showing) {
                nameShownAtMs = now()
                _state.update { it.copy(nameVisible = true) }
                scheduleHide()
            }
        }
    }

    private fun scheduleHide() {
        hideJob?.cancel()
        hideJob = viewModelScope.launch {
            val wait = SplashPolicy.hideAt(originMs, readyAtMs, nameShownAtMs) - now()
            if (wait > 0) delay(wait)
            if (_state.value.animate) {
                _state.update { it.copy(phase = SplashPhase.Hiding) }
                delay(SplashPolicy.FADE_OUT_MS)
            }
            _state.update { it.copy(phase = SplashPhase.Gone) }
            handle[KEY_DONE] = true
        }
    }

    companion object {
        const val KEY_DONE = "splash_done"
    }
}
