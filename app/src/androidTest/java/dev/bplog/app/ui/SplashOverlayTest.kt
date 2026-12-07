package dev.bplog.app.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import dev.bplog.app.R
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.bplog.app.ui.splash.IconBounds
import dev.bplog.app.ui.splash.SplashOverlay
import dev.bplog.app.ui.splash.SplashPhase
import dev.bplog.app.ui.splash.SplashState
import dev.bplog.app.ui.theme.BpLogTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The splash overlay on its own (contracts/splash-ui.md "What it shows" and "Accessibility"). */
@RunWith(AndroidJUnit4::class)
class SplashOverlayTest {

    @get:Rule
    val compose = createComposeRule()

    private val showing = SplashState(phase = SplashPhase.Showing, nameVisible = true)

    private fun show(state: SplashState = showing) = compose.setContent {
        BpLogTheme { SplashOverlay(state = state, onNameShown = {}) }
    }

    private fun assertNear(expected: Float, actual: Float, what: String) =
        assertTrue(abs(expected - actual) <= 1f, "$what: expected $expected, was $actual")

    @Test
    fun showsTheMarkAndTheName() {
        show()
        compose.onNodeWithTag(TestTags.SPLASH_MARK, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SPLASH_NAME, useUnmergedTree = true).assertIsDisplayed()
        val name = compose.onNodeWithTag(TestTags.SPLASH_NAME, useUnmergedTree = true).fetchSemanticsNode()
        assertEquals("BP Log", name.config[SemanticsProperties.Text].joinToString { it.text })
    }

    @Test
    fun showsNothingButTheMarkAndTheName() {
        show()
        // Item 4 of "What it shows": no readings, numbers, progress or buttons.
        compose.onNodeWithTag(TestTags.SPLASH_OVERLAY, useUnmergedTree = true).onChildren().fetchSemanticsNodes().let { nodes ->
            assertEquals(2, nodes.size)
        }
    }

    @Test
    fun drawsTheMarkWhereTheSystemSplashDrewIt() {
        val bounds = IconBounds(left = 100f, top = 240f, width = 600f, height = 600f)
        show(showing.copy(iconBounds = bounds))
        val mark = compose.onNodeWithTag(TestTags.SPLASH_MARK, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertNear(100f, mark.left, "left")
        assertNear(240f, mark.top, "top")
        assertNear(600f, mark.width, "width")
        assertNear(600f, mark.height, "height")

        // The name is centred under the mark's visible circle (two thirds of the icon).
        val name = compose.onNodeWithTag(TestTags.SPLASH_NAME, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertNear(400f, name.center.x, "name centre")
        assertTrue(name.top >= 240f + 300f + 200f, "name overlaps the mark: top ${name.top}")
    }

    @Test
    fun centresA288dpMarkWhenTheBoundsAreUnknown() {
        show()
        val root = compose.onNodeWithTag(TestTags.SPLASH_OVERLAY).fetchSemanticsNode().boundsInRoot
        val mark = compose.onNodeWithTag(TestTags.SPLASH_MARK, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val expected = with(compose.density) { 288.dp.toPx() }
        assertNear(expected, mark.width, "width")
        assertNear(root.center.x, mark.center.x, "centre x")
        assertNear(root.center.y, mark.center.y, "centre y")
    }

    @Test
    fun touchesDoNotReachTheScreenUnderneath() {
        val clicks = mutableIntStateOf(0)
        compose.setContent {
            BpLogTheme {
                Box(Modifier.fillMaxSize()) {
                    Text("Underneath", Modifier.size(200.dp).testTag("underneath").clickable { clicks.intValue++ })
                    SplashOverlay(state = showing, onNameShown = {})
                }
            }
        }
        compose.onNodeWithTag("underneath").performClick()
        compose.waitForIdle()
        assertEquals(0, clicks.intValue)
    }

    @Test
    fun talkBackSeesOneNodeNamedAfterTheApp() {
        show()
        compose.onNodeWithContentDescription("BP Log").assertExists()
        for (tag in listOf(TestTags.SPLASH_MARK, TestTags.SPLASH_NAME)) {
            val node = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
            assertTrue(SemanticsProperties.HideFromAccessibility in node.config, "$tag is visible to TalkBack")
        }
    }

    @Test
    fun nameContrastIsAtLeast4_5In_lightAndDark() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        for (night in listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES)) {
            val config = Configuration(app.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
            }
            val context = app.createConfigurationContext(config)
            val background = Color(context.getColor(R.color.splash_background))
            val text = Color(context.getColor(R.color.splash_on_background))
            val lighter = maxOf(background.luminance(), text.luminance())
            val darker = minOf(background.luminance(), text.luminance())
            val ratio = (lighter + 0.05f) / (darker + 0.05f)
            assertTrue(ratio >= 4.5f, "Contrast $ratio for night=$night")
        }
    }
}
