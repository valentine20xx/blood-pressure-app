package dev.bplog.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.ForcedSize
import dev.bplog.app.ui.splash.SplashOverlay
import dev.bplog.app.ui.splash.SplashPhase
import dev.bplog.app.ui.splash.SplashState
import kotlin.test.assertTrue
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.DarkMode
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.then
import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.Period
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.ReadingSummary
import dev.bplog.app.ui.about.AboutScreen
import dev.bplog.app.ui.about.AboutState
import dev.bplog.app.domain.backup.BackupCounts
import dev.bplog.app.domain.backup.BackupPasswordError
import dev.bplog.app.ui.backup.BackupProgress
import dev.bplog.app.ui.backup.BackupResultUi
import dev.bplog.app.ui.backup.BackupScreen
import dev.bplog.app.ui.backup.BackupState
import dev.bplog.app.ui.report.ReportProgress
import dev.bplog.app.ui.report.ReportScreen
import dev.bplog.app.ui.report.ReportState
import dev.bplog.app.ui.backup.PasswordDialogState
import dev.bplog.app.ui.backup.PasswordPurpose
import dev.bplog.app.ui.backup.RestoreConfirmUi
import dev.bplog.app.ui.backup.RestorePasswordState
import dev.bplog.app.ui.camera.CapturePhotoScreen
import dev.bplog.app.ui.camera.CapturePhotoState
import dev.bplog.app.ui.components.PhotoViewerDialog
import dev.bplog.app.ui.entry.EditReadingScreen
import dev.bplog.app.ui.entry.EditReadingState
import dev.bplog.app.ui.export.ExportScreen
import dev.bplog.app.ui.export.ExportState
import dev.bplog.app.ui.history.HistoryItemUi
import dev.bplog.app.ui.history.HistoryScreen
import dev.bplog.app.ui.history.HistoryState
import dev.bplog.app.ui.reminders.ReminderUi
import dev.bplog.app.ui.reminders.RemindersScreen
import dev.bplog.app.ui.reminders.RemindersState
import dev.bplog.app.ui.summary.ChartPoint
import dev.bplog.app.ui.summary.SummaryScreen
import dev.bplog.app.ui.summary.SummaryState
import dev.bplog.app.ui.summary.TrendChartData
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.UiText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * FR-020 (and 002 FR-021): every screen at 200% font size, in light and dark theme, keeps its
 * key actions reachable (by scrolling where needed), including the photo screens.
 */
@RunWith(Parameterized::class)
class FontScaleAndThemeTest(private val dark: Boolean) {

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "dark={0}")
        fun themes() = listOf(false, true)
    }

    @get:Rule
    val compose = createComposeRule()

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(2f) then DeviceConfigurationOverride.DarkMode(dark)) {
            BpLogTheme { content() }
        }
    }

    @Test
    fun history() {
        val items = (1L..5L).map {
            HistoryItemUi(it, "Nov 2$it, 2026, 7:42 AM", UiText.DynamicString("Nov 2$it, 2026, 7:42 AM"), 142, 88, 72, BpCategory.IsolatedSystolic(1), false)
        }
        show { HistoryScreen(state = HistoryState(items = items, isLoading = false), onAction = {}) }
        compose.onNodeWithTag(TestTags.ADD_READING).assertIsDisplayed()
        compose.onAllNodesWithTag(TestTags.HISTORY_ROW).onFirst().assertIsDisplayed()
        compose.onNodeWithContentDescription("More options").assertIsDisplayed()
    }

    @Test
    fun readingForm() {
        show {
            EditReadingScreen(
                state = EditReadingState(
                    systolic = "142", diastolic = "88", pulse = "72", arm = Arm.LEFT, note = "after coffee",
                    measuredAt = Instant.parse("2026-11-28T06:42:00Z"), zoneId = ZoneId.of("Europe/Berlin"),
                ),
                onAction = {},
            )
        }
        compose.onNodeWithTag(TestTags.SAVE).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.PICK_TIME).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.FIELD_NOTE).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun summary() {
        val end = 1_764_316_800_000L
        val day = 86_400_000L
        show {
            SummaryScreen(
                state = SummaryState(
                    period = Period.LAST_30_DAYS,
                    summary = ReadingSummary(6, 131, 83, 68, 122, 142, 79, 88, linkedMapOf(BpCategory.Normal to 3, BpCategory.HighNormal to 3)),
                    chart = TrendChartData(listOf(ChartPoint(end - 20 * day, 128, 84), ChartPoint(end - 3 * day, 135, 86)), end - 30 * day, end, 70, 150, "Oct 29, 2026", "Nov 28, 2026"),
                    chartDescription = UiText.DynamicString("Trend chart"),
                    isLoading = false,
                ),
                onAction = {},
            )
        }
        compose.onNodeWithContentDescription("Export").assertIsDisplayed()
        compose.onNodeWithText("All").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.TREND_CHART).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("not a diagnosis", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun export() {
        show {
            ExportScreen(
                state = ExportState(from = LocalDate.of(2026, 10, 29), to = LocalDate.of(2026, 11, 28), readingCount = 24, isLoading = false),
                onAction = {},
            )
        }
        compose.onNodeWithText("Save to device").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Share").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun reminders() {
        show {
            RemindersScreen(
                state = RemindersState(
                    reminders = listOf(ReminderUi(1, "7:30 AM", UiText.DynamicString("Mon, Tue, Wed, Thu, Fri"), true)),
                    exactAlarmsAllowed = false,
                    isLoading = false,
                ),
                onAction = {},
            )
        }
        compose.onNodeWithTag(TestTags.ADD_REMINDER).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.REMINDER_SWITCH).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Allow precise reminders").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun about() {
        show { AboutScreen(state = AboutState(), onAction = {}) }
        compose.onNodeWithText("Delete all data").performScrollTo().assertIsDisplayed()
    }

    // Feature 002: photo screens at 200% font, light and dark.

    private val photo = PhotoRef("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg")

    @Test
    fun readingFormWithPhoto() {
        show {
            EditReadingScreen(
                state = EditReadingState(
                    measuredAt = Instant.parse("2026-11-30T20:10:00Z"), zoneId = ZoneId.of("Europe/Berlin"),
                    photo = photo, cameraPermissionDenied = true,
                ),
                onAction = {},
            )
        }
        compose.onNodeWithTag(TestTags.SAVE).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.PHOTO_PREVIEW).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("With a photo, all fields are optional.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.TAKE_PHOTO).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.CHOOSE_IMAGE).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.REMOVE_PHOTO).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Open settings").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.FIELD_NOTE).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun historyWithPhotoReadings() {
        val items = listOf(
            HistoryItemUi(2, "Nov 30, 2026, 9:10 PM", UiText.DynamicString("Nov 30, 2026, 9:10 PM"), null, null, null, null, false, hasPhoto = true),
            HistoryItemUi(1, "Nov 30, 2026, 7:30 AM", UiText.DynamicString("Nov 30, 2026, 7:30 AM"), 131, null, null, null, false, hasPhoto = true),
        )
        show { HistoryScreen(state = HistoryState(items = items, isLoading = false), onAction = {}) }
        compose.onAllNodesWithText("Values not entered", useUnmergedTree = true).onFirst().assertIsDisplayed()
        compose.onAllNodesWithText("Photo", useUnmergedTree = true).onFirst().assertIsDisplayed()
        compose.onNodeWithText("131/– mmHg", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun photoViewer() {
        show { PhotoViewerDialog(photo = photo, contentDescription = "Photo of the monitor display", onDismiss = {}) }
        compose.onNodeWithContentDescription("Close photo").assertIsDisplayed()
        compose.onNodeWithContentDescription("Zoom in").assertIsDisplayed()
        compose.onNodeWithContentDescription("Zoom out").assertIsDisplayed()
    }

    @Test
    fun cameraScreen() {
        show {
            CapturePhotoScreen(
                state = CapturePhotoState(error = UiText.DynamicString("The photo couldn’t be saved.")),
                viewfinder = {},
                onAction = {},
            )
        }
        compose.onNodeWithTag(TestTags.CAMERA_SHUTTER).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.CAMERA_CLOSE).assertIsDisplayed()
        compose.onNodeWithText("Fit the monitor’s display in the frame").assertIsDisplayed()
        compose.onNodeWithText("The photo couldn’t be saved.").assertIsDisplayed()
    }

    @Test
    fun summaryWithReadingsLeftOut() {
        show {
            SummaryScreen(
                state = SummaryState(
                    summary = ReadingSummary(1, 128, 82, null, 128, 128, 82, 82, linkedMapOf(BpCategory.Normal to 1), excludedCount = 3),
                    excludedMessage = UiText.DynamicString("3 readings without values aren’t included"),
                    isLoading = false,
                ),
                onAction = {},
            )
        }
        compose.onNodeWithText("3 readings without values aren’t included").performScrollTo().assertIsDisplayed()
    }

    // Feature 003: Back up & restore screen and its dialogs at 200% font, light and dark (T043).

    @Test
    fun backupScreenIdle() {
        show { BackupScreen(state = BackupState(counts = BackupCounts(25, 5, 2)), onAction = {}) }
        compose.onNodeWithTag(TestTags.BACKUP_SAVE).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.BACKUP_SHARE).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.RESTORE).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").assertIsDisplayed()
    }

    @Test
    fun backupScreenProgressAndResult() {
        show {
            BackupScreen(
                state = BackupState(
                    counts = BackupCounts(25, 5, 2),
                    result = BackupResultUi(
                        UiText.DynamicString("Backup saved: 25 readings, 5 photos, 2 reminders"),
                        UiText.DynamicString("2 photos were missing and aren’t in the backup."),
                    ),
                ),
                onAction = {},
            )
        }
        compose.onNodeWithText("Backup saved", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("were missing", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun backupScreenWhileSaving() {
        show { BackupScreen(state = BackupState(counts = BackupCounts(25, 5, 2), progress = BackupProgress(3, 5)), onAction = {}) }
        compose.onNodeWithText("Saving photos: 3 of 5").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun backupPasswordDialog() {
        show {
            BackupScreen(
                state = BackupState(
                    counts = BackupCounts(25, 5, 2),
                    passwordDialog = PasswordDialogState(
                        PasswordPurpose.SAVE, "short", "shorter",
                        errors = listOf(BackupPasswordError.TooShort(8), BackupPasswordError.Differ),
                    ),
                ),
                onAction = {},
            )
        }
        compose.onNodeWithTag(TestTags.BACKUP_PASSWORD).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.BACKUP_PASSWORD_REPEAT).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Use at least 8 characters").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.BACKUP_PASSWORD_CONFIRM).assertIsDisplayed()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test
    fun restorePasswordDialog() {
        show {
            BackupScreen(
                state = BackupState(
                    counts = BackupCounts(0, 0, 0),
                    restorePassword = RestorePasswordState(error = UiText.DynamicString("Wrong password. Try again.")),
                ),
                onAction = {},
            )
        }
        compose.onNodeWithTag(TestTags.RESTORE_PASSWORD).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Wrong password. Try again.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.RESTORE_PASSWORD_CONFIRM).assertIsDisplayed()
    }

    @Test
    fun restoreConfirmDialog() {
        show {
            BackupScreen(
                state = BackupState(
                    counts = BackupCounts(25, 5, 2),
                    confirm = RestoreConfirmUi("Nov 20, 2026, 7:30 PM", BackupCounts(30, 6, 1), BackupCounts(25, 5, 2)),
                ),
                onAction = {},
            )
        }
        compose.onNodeWithText("This replaces", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.RESTORE_REPLACE).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.RESTORE_BACKUP_FIRST).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
    }

    // Feature 004: PDF report screen (FR-022).

    private val reportState = ReportState(from = LocalDate.of(2026, 3, 2), to = LocalDate.of(2026, 11, 28), readingCount = 124, isLoading = false)

    @Test
    fun reportScreenIdle() {
        show { ReportScreen(state = reportState, onAction = {}) }
        compose.onNodeWithText("124 readings in this range").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("not password protected", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.REPORT_SAVE).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.REPORT_SHARE).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").assertIsDisplayed()
    }

    @Test
    fun reportScreenWithARangeError() {
        show { ReportScreen(state = reportState.copy(from = LocalDate.of(2026, 11, 30)), onAction = {}) }
        compose.onNodeWithText("The start date must not be after the end date.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.REPORT_SAVE).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun reportScreenWhileWriting() {
        show { ReportScreen(state = reportState.copy(progress = ReportProgress(3, 7)), onAction = {}) }
        compose.onNodeWithText("Creating report… page 3 of 7").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Cancel").performScrollTo().assertIsDisplayed()
    }

    // Feature 005: splash overlay (FR-012, contracts/splash-ui.md "Accessibility and input" 3).

    private val splashState = SplashState(phase = SplashPhase.Showing, nameVisible = true)

    private fun assertSplashFits(widthDp: Int, heightDp: Int) {
        show {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(widthDp.dp, heightDp.dp))) {
                SplashOverlay(state = splashState, onNameShown = {})
            }
        }
        compose.onNodeWithTag(TestTags.SPLASH_MARK, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SPLASH_NAME, useUnmergedTree = true).assertIsDisplayed()
        val root = compose.onNodeWithTag(TestTags.SPLASH_OVERLAY).fetchSemanticsNode().boundsInRoot
        val mark = compose.onNodeWithTag(TestTags.SPLASH_MARK, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val name = compose.onNodeWithTag(TestTags.SPLASH_NAME, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(root.contains(name.topLeft) && root.contains(name.bottomRight - Offset(1f, 1f)), "Name clipped: $name in $root")
        // The name never overlaps the mark's visible circle (two thirds of the drawable, centred).
        val radius = mark.width / 3
        val circle = Rect(mark.center.x - radius, mark.center.y - radius, mark.center.x + radius, mark.center.y + radius)
        assertTrue(!circle.overlaps(name), "Name $name overlaps the mark's circle $circle")
    }

    @Test
    fun splashPortrait() = assertSplashFits(widthDp = 411, heightDp = 914)

    @Test
    fun splashLandscapeSmallPhone() = assertSplashFits(widthDp = 800, heightDp = 360)
}
