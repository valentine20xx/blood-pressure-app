package dev.bplog.app.ui.backup

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bplog.app.R
import dev.bplog.app.domain.backup.BackupCounts
import dev.bplog.app.domain.backup.BackupError
import dev.bplog.app.domain.backup.BackupPasswordError
import dev.bplog.app.domain.backup.BackupPasswordRules
import dev.bplog.app.domain.backup.BackupRepository
import dev.bplog.app.domain.backup.BackupStats
import dev.bplog.app.domain.backup.StagedRestore
import dev.bplog.app.domain.util.Result
import dev.bplog.app.ui.util.UiText
import dev.bplog.app.ui.util.toUiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

enum class PasswordPurpose { SAVE, SHARE }

/** The password dialog. Its text lives only here, never in SavedStateHandle (FR-016a). */
@Stable
data class PasswordDialogState(
    val purpose: PasswordPurpose,
    val password: String = "",
    val repeat: String = "",
    val passwordVisible: Boolean = false,
    val errors: List<BackupPasswordError> = emptyList(),
)

enum class ProgressKind { BACKUP, CHECK, RESTORE }

/** [total] 0 means the step has no known length yet (key derivation, reading data). */
data class BackupProgress(val done: Int, val total: Int, val kind: ProgressKind = ProgressKind.BACKUP)

/** The restore password dialog (one field). Its text lives only here (FR-016a). */
@Stable
data class RestorePasswordState(
    val password: String = "",
    val passwordVisible: Boolean = false,
    val error: UiText? = null,
)

/** The confirmation before replacing data (FR-008, FR-014). */
@Stable
data class RestoreConfirmUi(val createdAtText: String, val backup: BackupCounts, val current: BackupCounts) {
    val replacesData: Boolean get() = !current.isEmpty
}

data class BackupResultUi(val message: UiText, val missingPhotos: UiText?)

@Stable
data class BackupState(
    val counts: BackupCounts? = null,
    val passwordDialog: PasswordDialogState? = null,
    /** Non-null while a backup is being written. */
    val progress: BackupProgress? = null,
    val result: BackupResultUi? = null,
    val error: UiText? = null,
    val restorePassword: RestorePasswordState? = null,
    val confirm: RestoreConfirmUi? = null,
) {
    val isWorking: Boolean get() = progress != null
    val nothingToBackUp: Boolean get() = counts?.isEmpty == true
    val canBackUp: Boolean get() = counts != null && !counts.isEmpty && !isWorking
}

sealed interface BackupAction {
    data object OnBackUpClick : BackupAction
    data object OnShareClick : BackupAction
    data class OnPasswordChange(val value: String) : BackupAction
    data class OnRepeatChange(val value: String) : BackupAction
    data object OnTogglePasswordVisible : BackupAction
    data object OnPasswordConfirm : BackupAction
    data object OnPasswordDismiss : BackupAction

    /** The system "save as" screen returned [uri], or null if cancelled. */
    data class OnDestinationPicked(val uri: String?) : BackupAction

    // Restore (user story 2)
    data object OnRestoreClick : BackupAction

    /** The system file picker returned [uri], or null if cancelled. */
    data class OnBackupPicked(val uri: String?) : BackupAction
    data class OnRestorePasswordChange(val value: String) : BackupAction
    data object OnToggleRestorePasswordVisible : BackupAction
    data object OnRestorePasswordConfirm : BackupAction
    data object OnRestorePasswordDismiss : BackupAction
    data object OnReplaceClick : BackupAction
    data object OnBackUpFirstClick : BackupAction
    data object OnRestoreCancel : BackupAction

    /** Navigation, handled by the Root composable. */
    data object OnBackClick : BackupAction
}

sealed interface BackupEvent {
    /** Open the system "save as" screen with [fileName]. */
    data class PickDestination(val fileName: String) : BackupEvent

    /** Open the share sheet for the backup at [uri]. */
    data class Share(val uri: String) : BackupEvent

    /** Open the system file picker to choose a backup. */
    data object PickBackup : BackupEvent

    /** Restored reminders are on: ask for notification permission if it's missing (FR-012). */
    data object RequestNotificationPermission : BackupEvent
}

/**
 * The Back up & restore screen, backup part (specs/003-data-backup user story 1; data-model.md
 * "Backup lifecycle"). The password is turned into a [CharArray] when confirmed, kept only until
 * the backup is written or the destination is cancelled, and then cleared.
 */
class BackupViewModel(
    private val repository: BackupRepository,
    private val clock: () -> Instant,
    private val zone: () -> ZoneId,
    /** Outlives this ViewModel, so a staged restore can still be discarded in [onCleared]. */
    private val cleanupScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : ViewModel() {

    private val _state = MutableStateFlow(BackupState())
    val state: StateFlow<BackupState> = _state.asStateFlow()

    private val _events = Channel<BackupEvent>(Channel.BUFFERED)
    val events: Flow<BackupEvent> = _events.receiveAsFlow()

    /** The confirmed password, waiting for the user to pick where to save. */
    private var pendingPassword: CharArray? = null
    private var job: Job? = null

    /** The chosen backup file, between the file picker and the password. */
    private var pickedUri: String? = null

    /** A checked backup waiting for confirmation. */
    private var staged: StagedRestore? = null

    /** The confirmation to show again after "Back up current data first". */
    private var parkedConfirm: RestoreConfirmUi? = null

    init {
        viewModelScope.launch {
            repository.cleanLeftovers()
            loadCounts()
        }
    }

    fun onAction(action: BackupAction) {
        when (action) {
            BackupAction.OnBackUpClick -> openDialog(PasswordPurpose.SAVE)
            BackupAction.OnShareClick -> openDialog(PasswordPurpose.SHARE)
            is BackupAction.OnPasswordChange -> updateDialog { copy(password = action.value, errors = emptyList()) }
            is BackupAction.OnRepeatChange -> updateDialog { copy(repeat = action.value, errors = emptyList()) }
            BackupAction.OnTogglePasswordVisible -> updateDialog { copy(passwordVisible = !passwordVisible) }
            BackupAction.OnPasswordDismiss -> {
                _state.update { it.copy(passwordDialog = null) }
                returnToConfirm()
            }
            BackupAction.OnPasswordConfirm -> confirmPassword()
            is BackupAction.OnDestinationPicked -> destinationPicked(action.uri)
            BackupAction.OnRestoreClick -> {
                if (_state.value.isWorking) return
                _state.update { it.copy(error = null, result = null) }
                viewModelScope.launch { _events.send(BackupEvent.PickBackup) }
            }
            is BackupAction.OnBackupPicked -> backupPicked(action.uri)
            is BackupAction.OnRestorePasswordChange -> _state.update { s ->
                s.copy(restorePassword = s.restorePassword?.copy(password = action.value, error = null))
            }
            BackupAction.OnToggleRestorePasswordVisible -> _state.update { s ->
                s.copy(restorePassword = s.restorePassword?.let { it.copy(passwordVisible = !it.passwordVisible) })
            }
            BackupAction.OnRestorePasswordConfirm -> unlockAndStage()
            BackupAction.OnRestorePasswordDismiss -> {
                pickedUri = null
                _state.update { it.copy(restorePassword = null) }
            }
            BackupAction.OnReplaceClick -> replace()
            BackupAction.OnBackUpFirstClick -> {
                parkedConfirm = _state.value.confirm ?: return
                _state.update { it.copy(confirm = null) }
                openDialog(PasswordPurpose.SAVE)
            }
            BackupAction.OnRestoreCancel -> {
                _state.update { it.copy(confirm = null) }
                discardStaged()
            }
            BackupAction.OnBackClick -> Unit
        }
    }

    private fun openDialog(purpose: PasswordPurpose) {
        if (!_state.value.canBackUp) return
        clearPending()
        _state.update { it.copy(passwordDialog = PasswordDialogState(purpose), error = null) }
    }

    private inline fun updateDialog(change: PasswordDialogState.() -> PasswordDialogState) {
        _state.update { s -> s.copy(passwordDialog = s.passwordDialog?.change()) }
    }

    private fun confirmPassword() {
        val dialog = _state.value.passwordDialog ?: return
        val password = dialog.password.toCharArray()
        val repeat = dialog.repeat.toCharArray()
        val errors = BackupPasswordRules.validate(password, repeat)
        repeat.fill('\u0000')
        if (errors.isNotEmpty()) {
            password.fill('\u0000')
            updateDialog { copy(errors = errors) }
            return
        }
        _state.update { it.copy(passwordDialog = null) }
        when (dialog.purpose) {
            PasswordPurpose.SAVE -> {
                pendingPassword = password
                viewModelScope.launch { _events.send(BackupEvent.PickDestination(fileName())) }
            }
            PasswordPurpose.SHARE -> share(password)
        }
    }

    private fun destinationPicked(uri: String?) {
        val password = pendingPassword ?: return
        pendingPassword = null
        if (uri == null) {
            password.fill('\u0000')
            returnToConfirm()
            return
        }
        launchOperation {
            repository.createBackup(uri, password, ::onProgress)
        }
    }

    private fun share(password: CharArray) {
        launchOperation {
            when (val result = repository.createShareFile(fileName(), password, ::onProgress)) {
                is Result.Success -> {
                    _events.send(BackupEvent.Share(result.data.uri))
                    Result.Success(result.data.stats)
                }
                is Result.Error -> result
            }
        }
    }

    /** Runs a backup operation with progress, then shows its result or error. */
    private fun launchOperation(block: suspend () -> Result<BackupStats, BackupError>) {
        job = viewModelScope.launch {
            _state.update { it.copy(progress = BackupProgress(0, 0), result = null, error = null) }
            when (val result = block()) {
                is Result.Success -> _state.update { it.copy(progress = null, result = result.data.toResultUi()) }
                is Result.Error -> _state.update { it.copy(progress = null, error = result.error.toUiText()) }
            }
            loadCounts()
            returnToConfirm()
        }
    }

    /** After "Back up current data first", the restore confirmation comes back (FR-014). */
    private fun returnToConfirm() {
        val confirm = parkedConfirm ?: return
        parkedConfirm = null
        val current = _state.value.counts ?: confirm.current
        _state.update { it.copy(confirm = confirm.copy(current = current)) }
    }

    // --- Restore (user story 2; data-model.md "Restore lifecycle") ---

    private fun backupPicked(uri: String?) {
        if (uri == null) return
        discardStaged()
        viewModelScope.launch {
            when (val check = repository.checkFile(uri)) {
                is Result.Error -> _state.update { it.copy(error = check.error.toUiText()) }
                is Result.Success -> {
                    pickedUri = uri
                    _state.update { it.copy(restorePassword = RestorePasswordState(), error = null) }
                }
            }
        }
    }

    private fun unlockAndStage() {
        val uri = pickedUri ?: return
        val dialog = _state.value.restorePassword ?: return
        val password = dialog.password.toCharArray()
        _state.update { it.copy(restorePassword = null, progress = BackupProgress(0, 0, ProgressKind.CHECK)) }
        job = viewModelScope.launch {
            val result = repository.stage(uri, password) { done, total ->
                _state.update { it.copy(progress = BackupProgress(done, total, ProgressKind.CHECK)) }
            }
            password.fill('\u0000')
            when (result) {
                is Result.Success -> {
                    pickedUri = null
                    staged = result.data
                    val current = _state.value.counts ?: BackupCounts(0, 0, 0)
                    _state.update {
                        it.copy(progress = null, confirm = RestoreConfirmUi(format(result.data.createdAt), result.data.backup, current))
                    }
                }
                is Result.Error -> {
                    val wrongPassword = result.error == BackupError.WrongPassword
                    if (!wrongPassword) pickedUri = null
                    _state.update {
                        it.copy(
                            progress = null,
                            restorePassword = if (wrongPassword) RestorePasswordState(error = result.error.toUiText()) else null,
                            error = if (wrongPassword) null else result.error.toUiText(),
                        )
                    }
                }
            }
        }
    }

    private fun replace() {
        val toCommit = staged ?: return
        staged = null
        _state.update { it.copy(confirm = null, progress = BackupProgress(0, 0, ProgressKind.RESTORE), result = null, error = null) }
        job = viewModelScope.launch {
            when (val result = repository.commit(toCommit)) {
                is Result.Success -> {
                    val r = result.data
                    _state.update {
                        it.copy(
                            progress = null,
                            result = BackupResultUi(
                                UiText.StringResource(
                                    R.string.restore_finished,
                                    listOf(
                                        UiText.PluralResource(R.plurals.backup_readings, r.readings, listOf(r.readings)),
                                        UiText.PluralResource(R.plurals.backup_photos, r.photos, listOf(r.photos)),
                                        UiText.PluralResource(R.plurals.backup_reminders, r.reminders, listOf(r.reminders)),
                                    ),
                                ),
                                missingPhotos = null,
                            ),
                        )
                    }
                    if (r.hasEnabledReminder) _events.send(BackupEvent.RequestNotificationPermission)
                }
                is Result.Error -> _state.update { it.copy(progress = null, error = result.error.toUiText()) }
            }
            loadCounts()
        }
    }

    private fun discardStaged() {
        val s = staged ?: return
        staged = null
        cleanupScope.launch { repository.discard(s) }
    }

    private fun format(instant: Instant): String =
        instant.atZone(zone()).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))

    private fun onProgress(done: Int, total: Int) {
        _state.update { it.copy(progress = BackupProgress(done, total)) }
    }

    private suspend fun loadCounts() {
        val counts = (repository.counts() as? Result.Success)?.data ?: BackupCounts(0, 0, 0)
        _state.update { it.copy(counts = counts) }
    }

    private fun fileName(): String = "bp-log-backup_${clock().atZone(zone()).toLocalDate()}.bplog"

    private fun clearPending() {
        pendingPassword?.fill('\u0000')
        pendingPassword = null
    }

    override fun onCleared() {
        // The repository deletes a half-written file or staging when its job is cancelled (B11).
        job?.cancel()
        clearPending()
        discardStaged()
    }

    private fun BackupStats.toResultUi() = BackupResultUi(
        message = UiText.StringResource(
            R.string.backup_saved,
            listOf(
                UiText.PluralResource(R.plurals.backup_readings, readings, listOf(readings)),
                UiText.PluralResource(R.plurals.backup_photos, photos, listOf(photos)),
                UiText.PluralResource(R.plurals.backup_reminders, reminders, listOf(reminders)),
            ),
        ),
        missingPhotos = photosMissing.takeIf { it > 0 }?.let {
            UiText.PluralResource(R.plurals.backup_photos_missing, it, listOf(it))
        },
    )
}
