package dev.bplog.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.DarkMode
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.then
import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.Period
import dev.bplog.app.domain.model.ReadingSummary
import dev.bplog.app.ui.about.AboutScreen
import dev.bplog.app.ui.about.AboutState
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
 * FR-020: every screen at 200% font size, in light and dark theme, keeps its key actions
 * reachable (by scrolling where needed).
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
}
