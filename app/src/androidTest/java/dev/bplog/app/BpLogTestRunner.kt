package dev.bplog.app

import android.app.Application
import androidx.test.runner.AndroidJUnitRunner

/**
 * Turns the splash overlay off for instrumented tests (feature 005). Tests about the splash
 * (`SplashFlowTest`, `NotificationEntryTest`) turn it back on before launching the activity.
 */
class BpLogTestRunner : AndroidJUnitRunner() {
    override fun callApplicationOnCreate(app: Application) {
        MainActivity.splashOverlayEnabled = false
        super.callApplicationOnCreate(app)
    }
}
