package dev.bplog.app.ui.robots

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import dev.bplog.app.ui.TestTags

private const val TIMEOUT_MS = 5_000L

private fun ComposeTestRule.waitForText(text: String, substring: Boolean = true) =
    waitUntil(TIMEOUT_MS) { onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }

/** History screen (start screen). Every call returns the robot so steps chain. */
class HistoryRobot(private val rule: ComposeTestRule) {

    fun tapAddReading() = apply { rule.onNodeWithTag(TestTags.ADD_READING).performClick() }

    fun waitForReading(text: String) = apply { rule.waitForText(text) }

    fun assertReadingShown(text: String) = apply { rule.onNodeWithText(text, substring = true).assertIsDisplayed() }

    fun assertFirstRowShows(text: String) = apply {
        rule.onAllNodesWithTag(TestTags.HISTORY_ROW).onFirst().assert(hasAnyDescendant(hasText(text, substring = true)))
    }

    fun assertRowCount(count: Int) = apply { rule.onAllNodesWithTag(TestTags.HISTORY_ROW).assertCountEquals(count) }

    fun assertCategoryShown(label: String) = apply {
        rule.onAllNodesWithContentDescription("Category: $label", useUnmergedTree = true).onFirst().assertExists()
    }

    fun openReading(text: String) = apply { rule.onNodeWithText(text, substring = true).performClick() }

    fun tapDeleteOnFirstRow() = apply { rule.onAllNodesWithTag(TestTags.DELETE_READING).onFirst().performClick() }

    fun assertDeleteDialogShown() = apply { rule.onNodeWithText("Delete this reading?").assertIsDisplayed() }

    fun confirmDelete() = apply { rule.onNodeWithText("Delete").performClick() }

    fun cancelDialog() = apply { rule.onNodeWithText("Cancel").performClick() }

    fun waitForDeletedMessage() = apply { rule.waitForText("Reading deleted") }

    fun waitForSavedMessage() = apply { rule.waitForText("Reading saved") }

    fun tapUndo() = apply { rule.onNodeWithText("Undo").performClick() }

    fun openAbout() = apply {
        rule.onNodeWithContentDescription("More options").performClick()
        rule.onNodeWithText("About").performClick()
    }

    fun waitForEmptyState() = apply { rule.waitForText("No readings yet") }
}

/** Add/edit reading form. */
class EditReadingRobot(private val rule: ComposeTestRule) {

    fun assertOpen() = apply { rule.onNodeWithTag(TestTags.FIELD_SYSTOLIC).assertIsDisplayed() }

    fun assertTitle(title: String) = apply { rule.onNodeWithText(title).assertIsDisplayed() }

    fun typeValues(systolic: String, diastolic: String, pulse: String? = null) = apply {
        rule.onNodeWithTag(TestTags.FIELD_SYSTOLIC).performTextInput(systolic)
        rule.onNodeWithTag(TestTags.FIELD_DIASTOLIC).performTextInput(diastolic)
        if (pulse != null) rule.onNodeWithTag(TestTags.FIELD_PULSE).performTextInput(pulse)
    }

    fun replaceDiastolic(value: String) = apply { rule.onNodeWithTag(TestTags.FIELD_DIASTOLIC).performTextReplacement(value) }

    fun save() = apply { rule.onNodeWithTag(TestTags.SAVE).performClick() }

    fun assertMessage(text: String) = apply { rule.onNodeWithText(text).assertIsDisplayed() }

    fun assertFieldValue(value: String) = apply { rule.onNodeWithText(value).assertIsDisplayed() }

    fun deleteAndConfirm() = apply {
        rule.onNodeWithContentDescription("Delete reading").performClick()
        rule.onNodeWithText("Delete").performClick()
    }
}

/** Summary tab. */
class SummaryRobot(private val rule: ComposeTestRule) {

    fun open() = apply {
        rule.onNodeWithText("Summary").performClick()
        rule.waitUntil(TIMEOUT_MS) {
            rule.onAllNodes(hasText("Average", substring = true)).fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodes(hasText("No readings in this period", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun selectPeriod(label: String) = apply { rule.onNodeWithText(label).performClick() }

    fun waitForText(text: String) = apply { rule.waitForText(text) }

    fun assertShown(text: String) = apply { rule.onNodeWithText(text).assertIsDisplayed() }

    fun chartDescription(): String =
        rule.onNodeWithTag(TestTags.TREND_CHART).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()

    fun assertCategoryShown(label: String) = apply {
        rule.onAllNodesWithContentDescription("Category: $label", useUnmergedTree = true)
            .onFirst().performScrollTo().assertIsDisplayed()
    }

    fun assertDisclaimerShown() = apply {
        rule.onNodeWithText("not a diagnosis", substring = true).performScrollTo().assertIsDisplayed()
    }
}

/** About screen. */
class AboutRobot(private val rule: ComposeTestRule) {

    fun deleteAllDataWithBothConfirmations() = apply {
        rule.onNodeWithText("Delete all data").performScrollTo().performClick()
        rule.onNodeWithText("Continue").performClick()
        rule.onNodeWithText("Delete everything").performClick()
    }
}

/** Export screen. */
class ExportRobot(private val rule: ComposeTestRule) {

    fun openFromHistoryMenu() = apply {
        rule.onNodeWithContentDescription("More options").performClick()
        rule.onNodeWithText("Export").performClick()
        rule.onNodeWithText("Save to device").assertIsDisplayed()
    }

    fun waitForText(text: String) = apply { rule.waitForText(text) }

    fun tapSave() = apply { rule.onNodeWithText("Save to device").performScrollTo().performClick() }

    fun tapShare() = apply { rule.onNodeWithText("Share").performScrollTo().performClick() }
}

/** Reminders tab. */
class RemindersRobot(private val rule: ComposeTestRule) {

    fun open() = apply {
        rule.onNodeWithText("Reminders").performClick()
        rule.onNodeWithTag(TestTags.ADD_REMINDER).assertIsDisplayed()
    }

    fun tapAdd() = apply { rule.onNodeWithTag(TestTags.ADD_REMINDER).performClick() }

    fun toggleDay(shortName: String) = apply { rule.onNodeWithText(shortName).performClick() }

    fun saveEditor() = apply { rule.onNodeWithTag(TestTags.REMINDER_SAVE).performClick() }

    fun waitForText(text: String) = apply { rule.waitForText(text) }

    fun openFirstReminder() = apply { rule.onAllNodesWithTag(TestTags.REMINDER_ROW).onFirst().performClick() }

    fun toggleFirstSwitch() = apply { rule.onAllNodesWithTag(TestTags.REMINDER_SWITCH).onFirst().performClick() }

    fun deleteFirstAndConfirm() = apply {
        rule.onAllNodesWithTag(TestTags.DELETE_REMINDER).onFirst().performClick()
        rule.onNodeWithText("Delete").performClick()
    }

    fun waitForEmptyState() = apply { rule.waitForText("No reminders yet") }
}

/** Photo of the monitor display on the form and the camera screen (feature 002). */
class CameraRobot(private val rule: ComposeTestRule) {

    fun tapTakePhoto() = apply { rule.onNodeWithTag(TestTags.TAKE_PHOTO).performScrollTo().performClick() }

    /** Waits for the live viewfinder's shutter to be enabled, then takes the picture. */
    fun shoot() = apply {
        rule.waitUntil(15_000) {
            rule.onAllNodesWithTag(TestTags.CAMERA_SHUTTER).fetchSemanticsNodes().isNotEmpty()
        }
        // The camera needs a moment to start streaming before a capture succeeds.
        Thread.sleep(1_500)
        rule.onNodeWithTag(TestTags.CAMERA_SHUTTER).assertIsEnabled().performClick()
    }

    fun close() = apply {
        rule.waitUntil(15_000) { rule.onAllNodesWithTag(TestTags.CAMERA_CLOSE).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag(TestTags.CAMERA_CLOSE).performClick()
    }

    fun waitForPreview() = apply {
        rule.waitUntil(20_000) { rule.onAllNodesWithTag(TestTags.PHOTO_PREVIEW).fetchSemanticsNodes().isNotEmpty() }
    }

    fun assertNoPreview() = apply { rule.onNodeWithTag(TestTags.PHOTO_PREVIEW).assertDoesNotExist() }

    fun tapChooseImage() = apply { rule.onNodeWithTag(TestTags.CHOOSE_IMAGE).performScrollTo().performClick() }

    fun tapRemovePhoto() = apply { rule.onNodeWithTag(TestTags.REMOVE_PHOTO).performScrollTo().performClick() }

    fun waitForText(text: String) = apply { rule.waitForText(text) }
}
