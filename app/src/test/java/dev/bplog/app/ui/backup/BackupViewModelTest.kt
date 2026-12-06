package dev.bplog.app.ui.backup

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.bplog.app.R
import dev.bplog.app.domain.ReadingError
import dev.bplog.app.domain.ReminderError
import dev.bplog.app.domain.backup.BackupProblem
import dev.bplog.app.domain.backup.RestoreResult
import dev.bplog.app.domain.backup.BackupCounts
import dev.bplog.app.domain.backup.BackupError
import dev.bplog.app.domain.backup.BackupPasswordError
import dev.bplog.app.domain.backup.BackupStats
import dev.bplog.app.domain.util.Result
import dev.bplog.app.fakes.FakeBackupRepository
import dev.bplog.app.fakes.FixedClock
import dev.bplog.app.fakes.MainDispatcherRule
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The Back up & restore screen, backup part (specs/003-data-backup user story 1;
 * contracts/ui-navigation.md "Back up flow"; data-model.md "Backup lifecycle").
 */
class BackupViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val clock = FixedClock()
    private val repository = FakeBackupRepository()

    private fun viewModel(cleanupScope: CoroutineScope? = null) = if (cleanupScope == null) {
        BackupViewModel(repository, clock.clock, clock.zoneProvider)
    } else {
        BackupViewModel(repository, clock.clock, clock.zoneProvider, cleanupScope)
    }

    private fun BackupViewModel.enterPassword(password: String, repeat: String = password) {
        onAction(BackupAction.OnPasswordChange(password))
        onAction(BackupAction.OnRepeatChange(repeat))
        onAction(BackupAction.OnPasswordConfirm)
    }

    @Test
    fun countsAreLoadedAndBackupIsPossible() = runTest {
        val vm = viewModel()
        assertEquals(BackupCounts(25, 5, 2), vm.state.value.counts)
        assertTrue(vm.state.value.canBackUp)
    }

    @Test
    fun nothingToBackUpDisablesTheButtons() = runTest {
        repository.counts = BackupCounts(0, 0, 0)
        val vm = viewModel()
        assertFalse(vm.state.value.canBackUp)
        assertTrue(vm.state.value.nothingToBackUp)
    }

    @Test
    fun passwordRulesAreShownAndNothingHappens() = runTest {
        val vm = viewModel()
        vm.onAction(BackupAction.OnBackUpClick)
        assertEquals(PasswordPurpose.SAVE, vm.state.value.passwordDialog?.purpose)

        vm.enterPassword("abc", "abd")

        assertEquals(
            listOf(BackupPasswordError.TooShort(8), BackupPasswordError.Differ),
            vm.state.value.passwordDialog?.errors,
        )
        assertTrue(repository.targets.isEmpty())
    }

    @Test
    fun aValidPasswordAsksForADestinationWithTheContractFileName() = runTest {
        val vm = viewModel()
        vm.onAction(BackupAction.OnBackUpClick)
        vm.enterPassword("abcdefgh")

        assertNull(vm.state.value.passwordDialog)
        assertEquals(BackupEvent.PickDestination("bp-log-backup_2026-11-28.bplog"), vm.events.first())
    }

    @Test
    fun cancellingTheDestinationWritesNothingAndForgetsThePassword() = runTest {
        val vm = viewModel()
        vm.onAction(BackupAction.OnBackUpClick)
        vm.enterPassword("abcdefgh")
        vm.events.first()
        vm.onAction(BackupAction.OnDestinationPicked(null))

        assertTrue(repository.targets.isEmpty())
        assertNull(vm.state.value.result)
        // A later pick without a new password does nothing either.
        vm.onAction(BackupAction.OnDestinationPicked("content://downloads/1"))
        assertTrue(repository.targets.isEmpty())
    }

    @Test
    fun savingWritesTheBackupClearsThePasswordAndShowsTheCounts() = runTest {
        val vm = viewModel()
        vm.onAction(BackupAction.OnBackUpClick)
        vm.enterPassword("abcdefgh")
        vm.events.first()
        vm.onAction(BackupAction.OnDestinationPicked("content://downloads/1"))

        assertEquals(listOf("content://downloads/1"), repository.targets)
        assertEquals(listOf("abcdefgh"), repository.passwordTexts)
        assertTrue(repository.passwords.single().all { it == '\u0000' })
        val result = assertNotNull(vm.state.value.result)
        assertEquals(
            UiText.StringResource(
                R.string.backup_saved,
                listOf(
                    UiText.PluralResource(R.plurals.backup_readings, 25, listOf(25)),
                    UiText.PluralResource(R.plurals.backup_photos, 5, listOf(5)),
                    UiText.PluralResource(R.plurals.backup_reminders, 2, listOf(2)),
                ),
            ),
            result.message,
        )
        assertNull(result.missingPhotos)
        assertNull(vm.state.value.progress)
        assertNull(vm.state.value.error)
    }

    @Test
    fun progressIsShownWhileSaving() = runTest {
        repository.progress = listOf(0 to 2, 1 to 2, 2 to 2)
        val vm = viewModel()
        val seen = mutableListOf<BackupProgress?>()
        repository.afterProgress = { seen += vm.state.value.progress }
        vm.onAction(BackupAction.OnBackUpClick)
        vm.enterPassword("abcdefgh")
        vm.events.first()
        vm.onAction(BackupAction.OnDestinationPicked("content://downloads/1"))

        assertEquals<List<BackupProgress?>>(listOf(BackupProgress(0, 2), BackupProgress(1, 2), BackupProgress(2, 2)), seen)
        assertNull(vm.state.value.progress)
    }

    @Test
    fun missingPhotosAreReported() = runTest {
        repository.backupResult = Result.Success(BackupStats(24, 4, 2, photosMissing = 2))
        val vm = viewModel()
        vm.onAction(BackupAction.OnBackUpClick)
        vm.enterPassword("abcdefgh")
        vm.events.first()
        vm.onAction(BackupAction.OnDestinationPicked("content://downloads/1"))

        assertEquals(
            UiText.PluralResource(R.plurals.backup_photos_missing, 2, listOf(2)),
            vm.state.value.result?.missingPhotos,
        )
    }

    @Test
    fun anErrorIsShownWithItsMessage() = runTest {
        repository.backupResult = Result.Error(BackupError.DiskFull)
        val vm = viewModel()
        vm.onAction(BackupAction.OnBackUpClick)
        vm.enterPassword("abcdefgh")
        vm.events.first()
        vm.onAction(BackupAction.OnDestinationPicked("content://downloads/1"))

        assertEquals(UiText.StringResource(R.string.backup_error_disk_full), vm.state.value.error)
        assertNull(vm.state.value.result)
        assertTrue(repository.passwords.single().all { it == '\u0000' })
    }

    @Test
    fun shareWritesATemporaryFileAndOpensTheShareSheet() = runTest {
        val vm = viewModel()
        vm.onAction(BackupAction.OnShareClick)
        assertEquals(PasswordPurpose.SHARE, vm.state.value.passwordDialog?.purpose)
        vm.enterPassword("abcdefgh")

        assertEquals(listOf("bp-log-backup_2026-11-28.bplog"), repository.sharedNames)
        assertEquals(BackupEvent.Share("content://dev.bplog.app.fileprovider/backup/b.bplog"), vm.events.first())
        assertNotNull(vm.state.value.result)
    }

    @Test
    fun dismissingThePasswordDialogKeepsNothing() = runTest {
        val vm = viewModel()
        vm.onAction(BackupAction.OnBackUpClick)
        vm.onAction(BackupAction.OnPasswordChange("abcdefgh"))
        vm.onAction(BackupAction.OnPasswordDismiss)
        assertNull(vm.state.value.passwordDialog)

        vm.onAction(BackupAction.OnBackUpClick)
        assertEquals("", vm.state.value.passwordDialog?.password)
    }

    @Test
    fun showHidePasswordToggles() = runTest {
        val vm = viewModel()
        vm.onAction(BackupAction.OnBackUpClick)
        assertFalse(vm.state.value.passwordDialog!!.passwordVisible)
        vm.onAction(BackupAction.OnTogglePasswordVisible)
        assertTrue(vm.state.value.passwordDialog!!.passwordVisible)
    }

    @Test
    fun leftoversAreCleanedWhenTheScreenOpens() = runTest {
        viewModel()
        assertEquals(1, repository.leftoversCleaned)
    }

    // --- Restore (user story 2; contracts/ui-navigation.md "Restore flow") ---

    private suspend fun BackupViewModel.pickAndUnlock(password: String = "abcdefgh") {
        onAction(BackupAction.OnRestoreClick)
        assertEquals(BackupEvent.PickBackup, events.first())
        onAction(BackupAction.OnBackupPicked("content://downloads/backup.bplog"))
        onAction(BackupAction.OnRestorePasswordChange(password))
        onAction(BackupAction.OnRestorePasswordConfirm)
    }

    @Test
    fun cancellingTheFilePickerDoesNothing() = runTest {
        val vm = viewModel()
        vm.onAction(BackupAction.OnRestoreClick)
        vm.events.first()
        vm.onAction(BackupAction.OnBackupPicked(null))
        assertTrue(repository.checked.isEmpty())
        assertNull(vm.state.value.restorePassword)
    }

    @Test
    fun aFileThatIsNotABackupEndsTheFlowWithItsMessage() = runTest {
        repository.checkResult = Result.Error(BackupError.NotABackup)
        val vm = viewModel()
        vm.onAction(BackupAction.OnRestoreClick)
        vm.events.first()
        vm.onAction(BackupAction.OnBackupPicked("content://downloads/notes.csv"))

        assertNull(vm.state.value.restorePassword)
        assertEquals(UiText.StringResource(R.string.backup_error_not_a_backup), vm.state.value.error)
    }

    @Test
    fun aNewerBackupAsksToUpdateTheApp() = runTest {
        repository.checkResult = Result.Error(BackupError.NewerVersion)
        val vm = viewModel()
        vm.onAction(BackupAction.OnRestoreClick)
        vm.events.first()
        vm.onAction(BackupAction.OnBackupPicked("content://downloads/new.bplog"))
        assertEquals(UiText.StringResource(R.string.backup_error_newer_version), vm.state.value.error)
    }

    @Test
    fun aWrongPasswordKeepsTheDialogOpenForAnotherTry() = runTest {
        repository.stageResults = listOf(Result.Error(BackupError.WrongPassword), Result.Success(FakeBackupRepository.STAGED))
        val vm = viewModel()
        vm.pickAndUnlock("wrong-password")

        val dialog = assertNotNull(vm.state.value.restorePassword)
        assertEquals(UiText.StringResource(R.string.backup_error_wrong_password), dialog.error)
        assertEquals("", dialog.password, "the wrong password is cleared from the field")
        assertNull(vm.state.value.confirm)

        vm.onAction(BackupAction.OnRestorePasswordChange("right-password"))
        vm.onAction(BackupAction.OnRestorePasswordConfirm)

        assertNull(vm.state.value.restorePassword)
        assertNotNull(vm.state.value.confirm)
        assertEquals(listOf("wrong-password", "right-password"), repository.passwordTexts)
        assertTrue(repository.passwords.all { pw -> pw.all { it == '\u0000' } })
    }

    @Test
    fun invalidContentShowsTheFirstProblemAndHowManyMore() = runTest {
        repository.stageResults = listOf(
            Result.Error(
                BackupError.InvalidContent(
                    listOf(
                        BackupProblem.InvalidReading("2026-11-28 07:42", ReadingError.SystolicOutOfRange(60, 260)),
                        BackupProblem.InvalidReminder("24:00", ReminderError.InvalidTime),
                        BackupProblem.DuplicateId("2026-11-27 08:00", 5),
                    ),
                ),
            ),
        )
        val vm = viewModel()
        vm.pickAndUnlock()

        assertNull(vm.state.value.restorePassword)
        val error = assertIs<UiText.StringResource>(vm.state.value.error)
        assertEquals(R.string.backup_error_invalid_more, error.id)
        assertEquals(UiText.PluralResource(R.plurals.backup_more_problems, 2, listOf(2)), error.args[1])
    }

    @Test
    fun theConfirmationShowsTheBackupAndWarnsThatDataIsReplaced() = runTest {
        val vm = viewModel()
        vm.pickAndUnlock()

        val confirm = assertNotNull(vm.state.value.confirm)
        assertEquals(BackupCounts(30, 6, 1), confirm.backup)
        assertEquals(BackupCounts(25, 5, 2), confirm.current)
        assertTrue(confirm.replacesData)
        assertTrue(confirm.createdAtText.contains("2026") || confirm.createdAtText.contains("26"), confirm.createdAtText)
    }

    @Test
    fun withNoDataOnThePhoneThereIsNoReplaceWarning() = runTest {
        repository.counts = BackupCounts(0, 0, 0)
        val vm = viewModel()
        vm.pickAndUnlock()
        assertFalse(vm.state.value.confirm!!.replacesData)
    }

    @Test
    fun replacingCommitsShowsTheResultAndAsksForNotifications() = runTest {
        val vm = viewModel()
        vm.pickAndUnlock()
        vm.onAction(BackupAction.OnReplaceClick)

        assertEquals(listOf(FakeBackupRepository.STAGED), repository.committed)
        assertNull(vm.state.value.confirm)
        assertEquals(R.string.restore_finished, assertIs<UiText.StringResource>(vm.state.value.result?.message).id)
        assertEquals(BackupEvent.RequestNotificationPermission, vm.events.first())
    }

    @Test
    fun noNotificationRequestWithoutEnabledReminders() = runTest {
        repository.commitResult = Result.Success(RestoreResult(25, 5, 2, hasEnabledReminder = false))
        val vm = viewModel()
        vm.pickAndUnlock()
        vm.onAction(BackupAction.OnReplaceClick)
        vm.onAction(BackupAction.OnRestoreClick)
        assertEquals(BackupEvent.PickBackup, vm.events.first(), "the next event is the new pick, not a permission request")
    }

    @Test
    fun aFailedCommitShowsTheErrorAndNothingElse() = runTest {
        repository.commitResult = Result.Error(BackupError.DiskFull)
        val vm = viewModel()
        vm.pickAndUnlock()
        vm.onAction(BackupAction.OnReplaceClick)
        assertEquals(UiText.StringResource(R.string.backup_error_disk_full), vm.state.value.error)
        assertNull(vm.state.value.result)
    }

    @Test
    fun backingUpFirstReturnsToTheConfirmation() = runTest {
        val vm = viewModel()
        vm.pickAndUnlock()
        vm.onAction(BackupAction.OnBackUpFirstClick)
        assertNull(vm.state.value.confirm)
        assertEquals(PasswordPurpose.SAVE, vm.state.value.passwordDialog?.purpose)

        vm.enterPassword("another-password")
        assertEquals(BackupEvent.PickDestination("bp-log-backup_2026-11-28.bplog"), vm.events.first())
        vm.onAction(BackupAction.OnDestinationPicked("content://downloads/current.bplog"))

        assertEquals(listOf("content://downloads/current.bplog"), repository.targets)
        assertNotNull(vm.state.value.confirm, "back on the confirmation")
        assertTrue(repository.committed.isEmpty())
    }

    @Test
    fun cancellingTheBackUpFirstSaveAlsoReturnsToTheConfirmation() = runTest {
        val vm = viewModel()
        vm.pickAndUnlock()
        vm.onAction(BackupAction.OnBackUpFirstClick)
        vm.enterPassword("another-password")
        vm.events.first()
        vm.onAction(BackupAction.OnDestinationPicked(null))
        assertNotNull(vm.state.value.confirm)

        vm.onAction(BackupAction.OnBackUpFirstClick)
        vm.onAction(BackupAction.OnPasswordDismiss)
        assertNotNull(vm.state.value.confirm, "dismissing the password dialog also returns")
    }

    @Test
    fun cancelDiscardsTheStagedRestore() = runTest {
        val vm = viewModel(cleanupScope = this)
        vm.pickAndUnlock()
        vm.onAction(BackupAction.OnRestoreCancel)
        advanceUntilIdle()
        assertNull(vm.state.value.confirm)
        assertEquals(listOf(FakeBackupRepository.STAGED), repository.discarded)
    }

    @Test
    fun leavingTheScreenDiscardsTheStagedRestore() = runTest {
        val vm = viewModel(cleanupScope = this)
        vm.pickAndUnlock()
        val store = ViewModelStore()
        ViewModelProvider.create(store, viewModelFactory { initializer { vm } })[BackupViewModel::class]
        store.clear()
        advanceUntilIdle()
        assertEquals(listOf(FakeBackupRepository.STAGED), repository.discarded)
    }

    // --- Privacy (user story 3; FR-016a, research B11) ---

    @Test
    fun aRecreatedViewModelStartsWithEmptyPasswordFields() = runTest {
        val first = viewModel()
        first.onAction(BackupAction.OnBackUpClick)
        first.onAction(BackupAction.OnPasswordChange("typed-before-process-death"))

        val recreated = viewModel()
        assertNull(recreated.state.value.passwordDialog)
        assertNull(recreated.state.value.restorePassword)
        assertTrue(recreated.state.value.toString().contains("typed-before").not())
    }

    @Test
    fun theViewModelTakesNoSavedStateHandle() {
        // Nothing typed into a password field can end up in saved instance state.
        val parameters = BackupViewModel::class.java.constructors.flatMap { it.parameterTypes.toList() }
        assertTrue(parameters.none { it.name == "androidx.lifecycle.SavedStateHandle" }, "$parameters")
    }

    @Test
    fun manyWrongPasswordsNeverDiscardCommitOrDeleteAnything() = runTest {
        repository.stageResults = listOf(Result.Error(BackupError.WrongPassword))
        val vm = viewModel()
        vm.pickAndUnlock("wrong-0")
        repeat(19) { i ->
            vm.onAction(BackupAction.OnRestorePasswordChange("wrong-${i + 1}"))
            vm.onAction(BackupAction.OnRestorePasswordConfirm)
        }

        assertEquals(20, repository.staged.size)
        assertEquals(1, repository.checked.size)
        assertTrue(repository.discarded.isEmpty())
        assertTrue(repository.committed.isEmpty())
        assertNotNull(vm.state.value.restorePassword, "still asking")
        assertTrue(repository.passwords.all { pw -> pw.all { it == '\u0000' } }, "every attempt's password is cleared")
    }

    @Test
    fun dismissingTheRestorePasswordForgetsTheFile() = runTest {
        val vm = viewModel()
        vm.onAction(BackupAction.OnRestoreClick)
        vm.events.first()
        vm.onAction(BackupAction.OnBackupPicked("content://downloads/backup.bplog"))
        vm.onAction(BackupAction.OnRestorePasswordChange("abcdefgh"))
        vm.onAction(BackupAction.OnRestorePasswordDismiss)
        assertNull(vm.state.value.restorePassword)
        vm.onAction(BackupAction.OnRestorePasswordConfirm)
        assertTrue(repository.staged.isEmpty())
    }
}
