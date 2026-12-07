package dev.bplog.app

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.bplog.app.domain.SplashPolicy
import dev.bplog.app.reminders.ReminderNotifications
import dev.bplog.app.ui.navigation.BpLogNavHost
import dev.bplog.app.ui.splash.IconBounds
import dev.bplog.app.ui.splash.SplashAction
import dev.bplog.app.ui.splash.SplashOverlay
import dev.bplog.app.ui.splash.SplashPhase
import dev.bplog.app.ui.splash.SplashViewModel
import dev.bplog.app.ui.theme.BpLogTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    /** Set when a reminder notification was tapped; cleared once the form is open. */
    private val openAddReading = MutableStateFlow(false)

    /** Splash inputs, set in [onCreate] before [splash] is first read (research S6, S8). */
    private var splashOriginMs = 0L
    private var restored = false

    private val splash: SplashViewModel by viewModels {
        viewModelFactory {
            initializer {
                SplashViewModel(
                    handle = createSavedStateHandle(),
                    originMs = splashOriginMs,
                    now = SystemClock::uptimeMillis,
                    animate = ValueAnimator.areAnimatorsEnabled(),
                    restored = restored || !splashOverlayEnabled,
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val systemSplash = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        restored = savedInstanceState != null
        splashOriginMs = SplashPolicy.origin(
            firstActivityInProcess = firstActivityInProcess,
            processStartMs = Process.getStartUptimeMillis(),
            activityCreatedMs = SystemClock.uptimeMillis(),
        )
        firstActivityInProcess = false
        val splashViewModel = splash

        // Hand the system splash over to the overlay: read where the mark is, let the overlay
        // draw it there, then remove the system splash (research S3).
        systemSplash.setOnExitAnimationListener { provider ->
            if (splashViewModel.state.value.phase == SplashPhase.Gone) {
                provider.remove()
                return@setOnExitAnimationListener
            }
            val icon = provider.iconView
            val bounds = if (icon.width > 0 && icon.height > 0) {
                val location = IntArray(2)
                icon.getLocationInWindow(location)
                // The icon view shows the middle of the drawable: on Android 12+ the drawable is
                // 1.5 times the view (288 dp drawable in a 192 dp view, measured on API 37).
                val size = icon.width * if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 1.5f else 1f
                IconBounds(
                    left = location[0] + (icon.width - size) / 2,
                    top = location[1] + (icon.height - size) / 2,
                    width = size,
                    height = size,
                )
            } else {
                null
            }
            splashViewModel.onAction(SplashAction.IconBoundsKnown(bounds))
            // Two frames: one to recompose the overlay with the bounds, one to draw it.
            provider.view.postOnAnimation { provider.view.postOnAnimation { provider.remove() } }
        }

        // Only a fresh launch; after recreation the request has already been handled.
        if (savedInstanceState == null) handleOpenRequest(intent)
        setContent {
            val open by openAddReading.collectAsStateWithLifecycle()
            val splashState by splashViewModel.state.collectAsStateWithLifecycle()
            BpLogTheme {
                val splashShown = splashState.phase != SplashPhase.Gone
                Box {
                    // While the splash shows, TalkBack cannot move into the screen behind it (research S9).
                    Box(if (splashShown) Modifier.clearAndSetSemantics {} else Modifier) {
                        BpLogNavHost(
                            openAddReading = open,
                            onOpenAddReadingHandled = { openAddReading.value = false },
                            onFirstContentReady = { splashViewModel.onAction(SplashAction.ContentReady) },
                        )
                    }
                    if (splashShown) {
                        SplashOverlay(
                            state = splashState,
                            onNameShown = { splashViewModel.onAction(SplashAction.NameShown) },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Handled right away and never read again, so the activity keeps its original intent.
        handleOpenRequest(intent)
    }

    private fun handleOpenRequest(intent: Intent?) {
        if (intent?.getStringExtra(ReminderNotifications.EXTRA_OPEN) == ReminderNotifications.OPEN_ADD_READING) {
            intent.removeExtra(ReminderNotifications.EXTRA_OPEN)
            openAddReading.value = true
        }
    }

    companion object {
        /** True until the first MainActivity of this process is created (research S6). */
        private var firstActivityInProcess = true

        /**
         * Instrumented tests that are not about the splash turn the overlay off, so it does not
         * cover the screen they drive (see androidTest `BpLogTestRunner`). The system splash is
         * unaffected.
         */
        @VisibleForTesting
        @Volatile
        var splashOverlayEnabled = true
    }
}
