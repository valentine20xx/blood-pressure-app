package dev.bplog.app

import android.Manifest
import android.content.pm.FeatureInfo
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Constitution I and SC-008: only the permissions reminders and photos need, and never network access. */
@RunWith(AndroidJUnit4::class)
class PermissionsTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val requested: Set<String> by lazy {
        context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().toSet()
    }

    @Test
    fun noNetworkPermissions() {
        assertFalse(Manifest.permission.INTERNET in requested)
        assertFalse(Manifest.permission.ACCESS_NETWORK_STATE in requested)
        assertFalse(Manifest.permission.ACCESS_WIFI_STATE in requested)
    }

    @Test
    fun exactlyTheFeaturePermissions() {
        // AndroidX adds a signature permission for its own non-exported dynamic receivers; it is
        // private to this app and grants nothing to others.
        val androidxInternal = "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
        assertEquals(
            setOf(
                Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.RECEIVE_BOOT_COMPLETED,
                Manifest.permission.SCHEDULE_EXACT_ALARM,
                // Feature 002: asked for only on the first "Take photo".
                Manifest.permission.CAMERA,
            ),
            requested - androidxInternal,
        )
    }

    @Test
    fun cameraIsOptionalSoTheAppInstallsWithoutOne() {
        val features = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_CONFIGURATIONS)
            .reqFeatures.orEmpty()
        val camera = features.single { it.name == PackageManager.FEATURE_CAMERA_ANY }
        assertEquals(0, camera.flags and FeatureInfo.FLAG_REQUIRED)
    }
}
