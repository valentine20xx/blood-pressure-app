package dev.bplog.app.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.data.photo.FilePhotoStore
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.photo.TestImages
import dev.bplog.app.ui.components.PhotoViewerDialog
import dev.bplog.app.ui.theme.BpLogTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import kotlin.test.assertEquals

/** Full-screen photo viewer (specs/002-reading-photo FR-010, FR-021; contracts/ui-navigation.md "Photo viewer"). */
@RunWith(AndroidJUnit4::class)
class PhotoViewerTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val photo = PhotoRef("${UUID.randomUUID()}.jpg")
    private var dismissed = 0

    @Before
    fun setUp() {
        TestImages.jpeg(FilePhotoStore.photosDir(context), name = photo.fileName, width = 1200, height = 900)
        compose.setContent {
            BpLogTheme {
                PhotoViewerDialog(
                    photo = photo,
                    contentDescription = "Photo of the monitor display, taken Nov 30, 2026 9:10 PM",
                    onDismiss = { dismissed++ },
                )
            }
        }
    }

    @After
    fun tearDown() {
        FilePhotoStore.photosDir(context).resolve(photo.fileName).delete()
    }

    private fun assertZoom(text: String) {
        compose.onNodeWithTag(TestTags.PHOTO_VIEWER)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text))
    }

    @Test
    fun describesThePhotoWithItsTime() {
        compose.onNodeWithContentDescription("Photo of the monitor display, taken Nov 30, 2026 9:10 PM").assertExists()
        assertZoom("Zoom 1×")
    }

    @Test
    fun zoomButtonsChangeTheZoom() {
        compose.onNodeWithContentDescription("Zoom in").performClick()
        assertZoom("Zoom 2×")
        compose.onNodeWithContentDescription("Zoom in").performClick()
        assertZoom("Zoom 3×")
        compose.onNodeWithContentDescription("Zoom out").performClick()
        compose.onNodeWithContentDescription("Zoom out").performClick()
        assertZoom("Zoom 1×")
        compose.onNodeWithContentDescription("Zoom out").performClick() // already at the minimum
        assertZoom("Zoom 1×")
    }

    @Test
    fun doubleTapTogglesBetweenOneAndThreeTimes() {
        compose.onNodeWithTag(TestTags.PHOTO_VIEWER).performTouchInput { doubleClick() }
        assertZoom("Zoom 3×")
        compose.onNodeWithTag(TestTags.PHOTO_VIEWER).performTouchInput { doubleClick() }
        assertZoom("Zoom 1×")
    }

    @Test
    fun closeButtonDismisses() {
        compose.onNodeWithContentDescription("Close photo").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun backDismisses() {
        compose.waitForIdle()
        Espresso.pressBack()
        compose.waitForIdle()
        assertEquals(1, dismissed)
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertExists() = assertExists()
}
