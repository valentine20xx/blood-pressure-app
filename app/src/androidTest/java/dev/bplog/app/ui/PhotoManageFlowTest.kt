package dev.bplog.app.ui

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.espresso.Espresso
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.MainActivity
import dev.bplog.app.data.photo.FilePhotoStore
import dev.bplog.app.photo.TestImages
import dev.bplog.app.ui.robots.CameraRobot
import dev.bplog.app.ui.robots.EditReadingRobot
import dev.bplog.app.ui.robots.HistoryRobot
import dev.bplog.app.ui.robots.TestData
import org.hamcrest.Matchers.anyOf
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * specs/002-reading-photo user story 3 (quickstart.md "US3"). The system photo picker is
 * replaced by espresso-intents with a generated image taken "yesterday at 08:15".
 */
@RunWith(AndroidJUnit4::class)
class PhotoManageFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val data = TestData()
    private val history by lazy { HistoryRobot(compose) }
    private val form by lazy { EditReadingRobot(compose) }
    private val photo by lazy { CameraRobot(compose) }
    private val yesterday815 = LocalDate.now().minusDays(1).atTime(8, 15)
    private lateinit var picked: File

    @Before
    fun setUp() {
        data.clear()
        FilePhotoStore.photosDir(context).deleteRecursively()
        picked = TestImages.jpeg(
            File(context.cacheDir, "picker-test"),
            dateTimeOriginal = yesterday815.format(java.time.format.DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")),
        )
        Intents.init()
        intending(
            anyOf(
                hasAction(MediaStore.ACTION_PICK_IMAGES),
                hasAction("androidx.activity.result.contract.action.PICK_IMAGES"),
                hasAction(Intent.ACTION_OPEN_DOCUMENT),
            ),
        ).respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(picked))))
        compose.waitForIdle()
    }

    @After
    fun tearDown() {
        Intents.release()
        picked.parentFile?.deleteRecursively()
    }

    private fun photoFiles(): List<String> = FilePhotoStore.photosDir(context).list()?.toList().orEmpty()

    @Test
    fun newReadingTakesItsTimeFromTheChosenImage() {
        history.tapAddReading()
        Espresso.closeSoftKeyboard()
        photo.tapChooseImage().waitForPreview().waitForText("Time set from the photo")
        form.save()

        history.waitForSavedMessage()
        val stored = data.stored().single()
        assertEquals(yesterday815.atZone(ZoneId.systemDefault()).toInstant(), stored.measuredAt)
        assertNull(stored.systolic)
        assertEquals(listOf(assertNotNull(stored.photo).fileName), photoFiles())
        assertTrue(picked.exists(), "the chosen original is never changed or removed")
    }

    @Test
    fun addingAnImageToATypedReadingKeepsItsValuesAndTime() {
        data.seed(128, 82, ago = 2, unit = ChronoUnit.HOURS)
        val before = data.stored().single()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("128/82", substring = true).fetchSemanticsNodes().isNotEmpty() }
        history.openReading("128/82")
        photo.tapChooseImage().waitForPreview()
        form.save()

        history.waitForSavedMessage()
        val after = data.stored().single()
        assertEquals(128, after.systolic)
        assertEquals(82, after.diastolic)
        assertEquals(before.measuredAt, after.measuredAt)
        assertNotNull(after.photo)
        compose.onNodeWithText("Photo").assertExists()
    }

    @Test
    fun removingThePhotoOfAReadingWithoutValuesIsBlocked() {
        data.seedWithPhoto()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Values not entered").fetchSemanticsNodes().isNotEmpty() }
        history.openReading("Values not entered")
        photo.waitForPreview()
        Espresso.closeSoftKeyboard()
        photo.tapRemovePhoto().waitForText("Enter systolic and diastolic before removing the photo")

        compose.onNodeWithTag(TestTags.PHOTO_PREVIEW).assertExists()
        assertEquals(1, photoFiles().size)
    }

    @Test
    fun replacingThePhotoLeavesExactlyOneFile() {
        val id = data.seedWithPhoto(128, 82)
        val oldName = assertNotNull(data.stored().single().photo).fileName
        compose.waitUntil(5_000) { compose.onAllNodesWithText("128/82", substring = true).fetchSemanticsNodes().isNotEmpty() }
        history.openReading("128/82")
        photo.waitForPreview()
        Espresso.closeSoftKeyboard()
        photo.tapChooseImage()
        compose.waitUntil(10_000) { photoFiles().size == 2 }
        form.save()

        history.waitForSavedMessage()
        val newName = assertNotNull(data.stored().single { it.id == id }.photo).fileName
        assertNotEquals(oldName, newName)
        compose.waitUntil(5_000) { photoFiles() == listOf(newName) }
    }

    @Test
    fun removingAPhotoFromAReadingWithValuesDeletesTheFile() {
        data.seedWithPhoto(128, 82)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("128/82", substring = true).fetchSemanticsNodes().isNotEmpty() }
        history.openReading("128/82")
        photo.waitForPreview()
        Espresso.closeSoftKeyboard()
        photo.tapRemovePhoto().assertNoPreview()
        form.save()

        history.waitForSavedMessage()
        assertNull(data.stored().single().photo)
        compose.waitUntil(5_000) { photoFiles().isEmpty() }
    }

    @Test
    fun deleteAndUndoKeepThePhotoAndTheFileGoesWhenUndoEnds() {
        data.seedWithPhoto()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Values not entered").fetchSemanticsNodes().isNotEmpty() }

        history.tapDeleteOnFirstRow().confirmDelete().waitForDeletedMessage().tapUndo()
        compose.waitUntil(5_000) { data.stored().isNotEmpty() }
        assertNotNull(data.stored().single().photo)
        assertEquals(1, photoFiles().size)

        history.tapDeleteOnFirstRow().confirmDelete().waitForDeletedMessage()
        // The snackbar is long (10 s); the file goes once it ends without Undo.
        compose.waitUntil(20_000) { photoFiles().isEmpty() }
        assertTrue(data.stored().isEmpty())
    }
}
