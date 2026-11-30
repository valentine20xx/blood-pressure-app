package dev.bplog.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
 * specs/002-reading-photo user stories 1 and 2 (quickstart.md "US1", "US2"). The camera tests
 * use the emulator's virtual camera and are skipped on devices without one.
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
        data.clear()
        FilePhotoStore.photosDir(context).deleteRecursively()
        compose.waitForIdle()
    }

    /** Camera tests are skipped on devices without a camera; the rest of the file still runs. */
    private fun assumeCamera() = assumeTrue(context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY))

    private fun photoFiles(): List<String> = FilePhotoStore.photosDir(context).list()?.toList().orEmpty()

    @Test
    fun photoOnlyReadingIsSavedInThreeInteractions() {
        assumeCamera()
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
        assumeCamera()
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
        assumeCamera()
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

    // User story 2 (quickstart.md "US2"): fill in values from the photo. Seeded directly, so it
    // doesn't depend on the camera.

    @Test
    fun valuesAreFilledInLaterWhileLookingAtThePhoto() {
        data.seedWithPhoto()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Values not entered").fetchSemanticsNodes().isNotEmpty() }
        history.openReading("Values not entered")

        camera.waitForPreview()
        compose.onNodeWithTag(TestTags.PHOTO_PREVIEW).performClick()
        compose.onNodeWithTag(TestTags.PHOTO_VIEWER).assertExists()
        compose.onNodeWithContentDescription("Zoom in").performClick()
        compose.onNodeWithContentDescription("Close photo").performClick()
        compose.onNodeWithTag(TestTags.PHOTO_VIEWER).assertDoesNotExist()

        form.typeValues("135", "86").save()
        history.waitForSavedMessage().assertReadingShown("135/86").assertCategoryShown("High normal")
        compose.onNodeWithText("Photo").assertExists()

        val stored = data.stored().single()
        assertEquals(135, stored.systolic)
        assertEquals(86, stored.diastolic)
        assertNotNull(stored.photo)
    }
}
