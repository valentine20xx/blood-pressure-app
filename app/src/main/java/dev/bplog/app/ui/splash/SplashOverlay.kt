package dev.bplog.app.ui.splash

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.bplog.app.R
import dev.bplog.app.domain.SplashPolicy
import dev.bplog.app.ui.TestTags
import kotlin.math.roundToInt

/** Size of the system splash icon when it has no icon background (research S3). */
private val FallbackIconSize = 288.dp

/** Space between the mark's visible circle and the name (contracts/splash-ui.md item 3). */
private val NameGap = 24.dp

/**
 * The in-app part of the splash (feature 005, research S2): the same mark the system splash
 * drew, at the same place, with the app name below it. It covers the app while it loads, takes
 * every touch, and is one TalkBack node labelled with the app name (research S9).
 */
@Composable
fun SplashOverlay(
    state: SplashState,
    onNameShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appName = stringResource(R.string.app_name)
    LaunchedEffect(Unit) { onNameShown() }

    val overlayAlpha by animateFloatAsState(
        targetValue = if (state.phase == SplashPhase.Showing) 1f else 0f,
        animationSpec = if (state.animate) tween(SplashPolicy.FADE_OUT_MS.toInt()) else snap(),
        label = "splashFadeOut",
    )
    val nameAlpha by animateFloatAsState(
        targetValue = if (state.nameVisible) 1f else 0f,
        animationSpec = if (state.animate) tween(SplashPolicy.NAME_FADE_IN_MS.toInt()) else snap(),
        label = "splashNameFadeIn",
    )

    Layout(
        modifier = modifier
            .fillMaxSize()
            .alpha(overlayAlpha)
            .background(colorResource(R.color.splash_background))
            // Taps never reach the screen underneath while the splash is shown.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
            .testTag(TestTags.SPLASH_OVERLAY)
            .semantics { contentDescription = appName },
        content = {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier
                    .testTag(TestTags.SPLASH_MARK)
                    .semantics { hideFromAccessibility() },
            )
            Text(
                text = appName,
                color = colorResource(R.color.splash_on_background),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .alpha(nameAlpha)
                    .testTag(TestTags.SPLASH_NAME)
                    .semantics { hideFromAccessibility() },
            )
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val bounds = state.iconBounds
        val iconSize = bounds?.width?.roundToInt() ?: FallbackIconSize.roundToPx()
        val iconLeft = bounds?.left?.roundToInt() ?: ((width - iconSize) / 2)
        val iconTop = bounds?.top?.roundToInt() ?: ((height - iconSize) / 2)
        val mark = measurables[0].measure(Constraints.fixed(iconSize, iconSize))

        // The visible circle of a splash icon is two thirds of the icon view.
        val circleRadius = iconSize / 3
        val centerX = iconLeft + iconSize / 2
        val centerY = iconTop + iconSize / 2
        val gap = NameGap.roundToPx()
        val name = measurables[1].measure(Constraints(maxWidth = width - 2 * gap))

        val belowTop = centerY + circleRadius + gap
        val fitsBelow = belowTop + name.height <= height - gap
        val (nameX, nameY) = if (fitsBelow) {
            (centerX - name.width / 2) to belowTop
        } else {
            // Large text in landscape: beside the mark on the end side.
            val endX = centerX + circleRadius + gap
            (if (layoutDirection == LayoutDirection.Ltr) endX else centerX - circleRadius - gap - name.width) to
                (centerY - name.height / 2)
        }

        layout(width, height) {
            mark.place(iconLeft, iconTop)
            name.place(nameX.coerceIn(0, maxOf(0, width - name.width)), nameY.coerceIn(0, maxOf(0, height - name.height)))
        }
    }
}
