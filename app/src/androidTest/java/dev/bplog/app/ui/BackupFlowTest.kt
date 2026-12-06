package dev.bplog.app.ui

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import dev.bplog.app.BpLogApplication
import dev.bplog.app.data.backup.AndroidBackupRepository
import kotlinx.coroutines.runBlocking
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.espresso.Espresso
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.matcher.RootMatchers
import androidx.test.espresso.matcher.ViewMatchers
import org.hamcrest.Matcher
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.MainActivity
import dev.bplog.app.ui.robots.TestData
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit.HOURS
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

/**
 * specs/003-data-backup user story 1 through the app (quickstart.md "US1"). The system "save as"
 * screen and share sheet are answered by espresso-intents, so nothing leaves the test.
 */
@RunWith(AndroidJUnit4::class)
class BackupFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val data = TestData()
    private val saved = File(context.cacheDir, "backup-flow-test.bplog")
    private val expectedName = "bp-log-backup_${LocalDate.now()}.bplog"

    @Before
    fun setUp() {
        data.clear()
        saved.delete()
        Intents.init()
        intending(hasAction(Intent.ACTION_CREATE_DOCUMENT))
            .respondWith(ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(saved))))
        intending(hasAction(Intent.ACTION_CHOOSER)).respondWith(ActivityResult(Activity.RESULT_OK, null))
        compose.waitForIdle()
    }

    @After
    fun tearDown() {
        Intents.release()
        saved.delete()
    }

    private fun waitForText(text: String, timeoutMs: Long = 20_000) = compose.waitUntil(timeoutMs) {
        compose.onAllNodes(androidx.compose.ui.test.hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openBackupScreen() {
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Back up & restore").performClick()
        waitForText("Back up")
    }

    private fun enterPassword(password: String, repeat: String = password) {
        compose.onNodeWithTag(TestTags.BACKUP_PASSWORD).performTextInput(password)
        compose.onNodeWithTag(TestTags.BACKUP_PASSWORD_REPEAT).performTextInput(repeat)
        Espresso.closeSoftKeyboard()
        compose.onNodeWithTag(TestTags.BACKUP_PASSWORD_CONFIRM).performClick()
    }

    @Test
    fun backupIsSavedAfterAPasswordAndAPlace() {
        data.seed(128, 82, ago = 2, unit = HOURS)
        data.seedWithPhoto(ago = 1, unit = HOURS)
        openBackupScreen()

        compose.onNodeWithTag(TestTags.BACKUP_SAVE).performClick()
        waitForText("forget", 5_000)
        enterPassword("short")
        waitForText("at least 8 characters", 5_000)
        compose.onNodeWithTag(TestTags.BACKUP_PASSWORD).performTextInput("-but-longer")
        compose.onNodeWithTag(TestTags.BACKUP_PASSWORD_REPEAT).performTextInput("-but-longer")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithTag(TestTags.BACKUP_PASSWORD_CONFIRM).performClick()

        waitForText("Backup saved")
        compose.onNodeWithText("2 readings", substring = true).assertExists()
        compose.onNodeWithText("1 photo", substring = true).assertExists()
        intended(allOf(hasAction(Intent.ACTION_CREATE_DOCUMENT), hasExtra(Intent.EXTRA_TITLE, expectedName)))
        assertContentEquals("BPLOGBAK".toByteArray(), saved.readBytes().copyOf(8))
    }

    @Test
    fun shareOpensTheChooserWithABackupFile() {
        data.seed(128, 82, ago = 2, unit = HOURS)
        openBackupScreen()

        compose.onNodeWithTag(TestTags.BACKUP_SHARE).performClick()
        enterPassword("abcdefgh")

        waitForText("Backup saved")
        intended(hasAction(Intent.ACTION_CHOOSER))
        val shared = File(File(context.cacheDir, "backup"), expectedName)
        assertTrue(shared.exists())
    }

    @Test
    fun nothingToBackUpDisablesTheButtons() {
        openBackupScreen()
        waitForText("nothing to back up", 5_000)
        compose.onNodeWithTag(TestTags.BACKUP_SAVE).assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.BACKUP_SHARE).assertIsNotEnabled()
    }

    // --- Restore (user story 2, quickstart.md "US2") ---

    private val backupFile = File(context.cacheDir, "backup-flow-restore.bplog")
    private val restorePassword = "restore-test-password"

    /** A backup of the current data, made with the real repository (few KDF rounds, recorded in the file). */
    private fun makeBackup() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<BpLogApplication>()
        val repo = AndroidBackupRepository(
            context = app,
            database = app.container.database,
            reminderScheduler = app.container.reminderScheduler,
            clock = { java.time.Instant.now() },
            appVersion = "test",
            iterations = 1_000,
        )
        repo.createBackup(Uri.fromFile(backupFile).toString(), restorePassword.toCharArray()) { _, _ -> }
    }

    private fun answerOpenDocumentWithTheBackup() {
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
            .respondWith(ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(backupFile))))
    }

    private fun enterRestorePassword(password: String) {
        compose.onNodeWithTag(TestTags.RESTORE_PASSWORD).performTextReplacement(password)
        Espresso.closeSoftKeyboard()
        compose.onNodeWithTag(TestTags.RESTORE_PASSWORD_CONFIRM).performClick()
    }

    @Test
    fun restoreBringsTheDataBackAfterTheRightPassword() {
        data.seed(128, 82, ago = 2, unit = HOURS)
        data.seedWithPhoto(ago = 1, unit = HOURS)
        makeBackup()
        data.clear()
        answerOpenDocumentWithTheBackup()
        openBackupScreen()

        compose.onNodeWithTag(TestTags.RESTORE).performClick()
        waitForText("password", 5_000)
        enterRestorePassword("not-the-password")
        waitForText("Wrong password. Try again.")
        enterRestorePassword(restorePassword)

        waitForText("Backup from")
        compose.onNodeWithText("2 readings", substring = true).assertExists()
        compose.onNodeWithText("This replaces", substring = true).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.RESTORE_REPLACE).performClick()

        waitForText("Restore finished")
        val stored = data.stored()
        assertTrue(stored.size == 2 && stored.any { it.systolic == 128 } && stored.any { it.photo != null }, "$stored")
        backupFile.delete()
    }

    @Test
    fun backingUpCurrentDataFirstThenReplacing() {
        data.seed(128, 82, ago = 2, unit = HOURS)
        makeBackup()
        data.seed(140, 90, ago = 1, unit = HOURS) // now 2 readings on the phone, 1 in the backup
        answerOpenDocumentWithTheBackup()
        openBackupScreen()

        compose.onNodeWithTag(TestTags.RESTORE).performClick()
        enterRestorePassword(restorePassword)
        waitForText("This replaces")
        compose.onNodeWithTag(TestTags.RESTORE_BACKUP_FIRST).performClick()
        enterPassword("current-data-password")
        waitForText("Backup saved")
        assertContentEquals("BPLOGBAK".toByteArray(), saved.readBytes().copyOf(8))

        waitForText("Backup from")
        compose.onNodeWithTag(TestTags.RESTORE_REPLACE).performClick()
        waitForText("Restore finished")
        assertTrue(data.stored().single().systolic == 128)
        backupFile.delete()
    }

    @Test
    fun aFileThatIsNotABackupIsRefused() {
        data.seed(128, 82, ago = 2, unit = HOURS)
        backupFile.writeText("measured_at,time_zone\r\n")
        answerOpenDocumentWithTheBackup()
        openBackupScreen()

        compose.onNodeWithTag(TestTags.RESTORE).performClick()
        waitForText("isn’t a BP Log backup")
        assertTrue(data.stored().size == 1)
        backupFile.delete()
    }

    // --- Privacy (user story 3): password dialogs can't be captured (T041) ---

    /** The window flags of the dialog that is showing. */
    private fun dialogWindowFlags(): Int {
        var flags = 0
        Espresso.onView(ViewMatchers.isRoot()).inRoot(RootMatchers.isDialog()).perform(
            object : ViewAction {
                override fun getConstraints(): Matcher<View> = ViewMatchers.isRoot()
                override fun getDescription() = "read the dialog window's flags"
                override fun perform(uiController: UiController, view: View) {
                    flags = (view.rootView.layoutParams as WindowManager.LayoutParams).flags
                }
            },
        )
        return flags
    }

    @Test
    fun passwordDialogsBlockScreenshots() {
        data.seed(128, 82, ago = 2, unit = HOURS)
        makeBackup()
        answerOpenDocumentWithTheBackup()
        openBackupScreen()

        compose.onNodeWithTag(TestTags.BACKUP_SAVE).performClick()
        compose.waitForIdle()
        assertTrue(dialogWindowFlags() and WindowManager.LayoutParams.FLAG_SECURE != 0, "backup password dialog")
        Espresso.pressBack()

        compose.onNodeWithTag(TestTags.RESTORE).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag(TestTags.RESTORE_PASSWORD).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(dialogWindowFlags() and WindowManager.LayoutParams.FLAG_SECURE != 0, "restore password dialog")
        backupFile.delete()
    }
}
