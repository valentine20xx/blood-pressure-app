package dev.bplog.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import dev.bplog.app.MainActivity
import dev.bplog.app.data.photo.FilePhotoStore
import dev.bplog.app.ui.robots.CameraRobot
import dev.bplog.app.ui.robots.EditReadingRobot
import dev.bplog.app.ui.robots.HistoryRobot
import dev.bplog.app.ui.robots.TestData
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * specs/002-reading-photo user story 1 on the emulator's virtual camera (quickstart.md "US1").
 * Skipped on devices without a camera.
 */
@RunWith(AndroidJUnit4::class)
class PhotoReadingFlowTest {

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(GrantPermissionRule.grant(Manifest.permission.CAMERA))
        .around(compose)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val data = TestData()
    private val history by lazy { HistoryRobot(compose) }
    private val form by lazy { EditReadingRobot(compose) }
    private val camera by lazy { CameraRobot(compose) }

    @Before
    fun setUp() {
        assumeTrue(context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY))
        data.clear()
        FilePhotoStore.photosDir(context).deleteRecursively()
        compose.waitForIdle()
    }

    private fun photoFiles(): List<String> = FilePhotoStore.photosDir(context).list()?.toList().orEmpty()

    @Test
    fun photoOnlyReadingIsSavedInThreeInteractions() {
        history.tapAddReading() // 1
        Espresso.closeSoftKeyboard()
        camera.tapTakePhoto() // 2
        camera.shoot() // the camera's own shutter, not counted
        camera.waitForPreview()
        form.save() // 3

        history.waitForSavedMessage()
        compose.onNodeWithText("Values not entered").assertExists()
        compose.onNodeWithText("Photo").assertExists()

        val stored = data.stored().single()
        assertNull(stored.systolic)
        assertNull(stored.diastolic)
        val photo = assertNotNull(stored.photo)
        assertEquals(listOf(photo.fileName), photoFiles())
        assertTrue(File(FilePhotoStore.photosDir(context), photo.fileName).length() > 0)
        assertTrue(!FilePhotoStore.captureFile(context).exists(), "the raw capture must not stay in the cache")
    }

    @Test
    fun closingTheCameraLeavesTheFormUnchanged() {
        history.tapAddReading()
        form.typeValues("128", "82")
        Espresso.closeSoftKeyboard()
        camera.tapTakePhoto()
        camera.close()

        form.assertOpen().assertFieldValue("128")
        camera.assertNoPreview()
        assertTrue(photoFiles().isEmpty())
    }

    @Test
    fun leavingTheFormWithoutSavingDeletesTheDraftPhoto() {
        history.tapAddReading()
        Espresso.closeSoftKeyboard()
        camera.tapTakePhoto()
        camera.shoot()
        camera.waitForPreview()
        assertEquals(1, photoFiles().size)

        Espresso.pressBack()
        compose.waitUntil(5_000) { photoFiles().isEmpty() }
        assertTrue(data.stored().isEmpty())
    }
}
