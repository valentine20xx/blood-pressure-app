package dev.bplog.app.ui.reminders

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bplog.app.R
import dev.bplog.app.domain.ReminderError
import dev.bplog.app.domain.ReminderLocalDataSource
import dev.bplog.app.domain.ReminderSchedule
import dev.bplog.app.domain.ReminderScheduler
import dev.bplog.app.domain.model.Reminder
import dev.bplog.app.domain.util.Result
import dev.bplog.app.ui.util.UiText
import dev.bplog.app.ui.util.toUiText
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** One row of the reminders list, ready to display. */
data class ReminderUi(
    val id: Long,
    val timeText: String,
    val daysText: UiText,
    val enabled: Boolean,
)

/** The add/edit dialog. [id] null means a new reminder. */
@Stable
data class ReminderEditor(
    val id: Long?,
    val hour: Int,
    val minute: Int,
    val days: Set<DayOfWeek>,
    val errors: List<ReminderError> = emptyList(),
) {
    val isNew: Boolean get() = id == null
    val timeText: String get() = formatTime(hour, minute)
    val daysError: UiText? get() = errors.firstOrNull { it == ReminderError.NoDaysSelected }?.toUiText()
}

@Stable
data class RemindersState(
    val reminders: List<ReminderUi> = emptyList(),
    val isLoading: Boolean = true,
    val editor: ReminderEditor? = null,
    val showTimePicker: Boolean = false,
    val confirmDeleteId: Long? = null,
    val notificationsAllowed: Boolean = true,
    val exactAlarmsAllowed: Boolean = true,
    /** The first reminder was created and the system notification prompt hasn't been answered yet. */
    val awaitingNotificationAnswer: Boolean = false,
    /** FR-018c: after the first reminder, offer precise reminders so they aren't up to 10 minutes late. */
    val showPreciseRemindersDialog: Boolean = false,
) {
    val isEmpty: Boolean get() = !isLoading && reminders.isEmpty()

    /**
     * FR-018a: explain why reminders won't appear, once there is a reminder to miss. Hidden while
     * the system prompt is still open, so the notice doesn't show up behind it.
     */
    val showNotificationsOffNotice: Boolean
        get() = reminders.isNotEmpty() && !notificationsAllowed && !awaitingNotificationAnswer

    /** research R12: optional, only relevant while notifications can actually appear. */
    val showExactAlarmNotice: Boolean
        get() = notificationsAllowed && !exactAlarmsAllowed && reminders.any { it.enabled }
}

sealed interface RemindersAction {
    data object OnAddClick : RemindersAction
    data class OnReminderClick(val id: Long) : RemindersAction
    data class OnToggle(val id: Long, val enabled: Boolean) : RemindersAction
    data class OnDeleteClick(val id: Long) : RemindersAction
    data object OnDeleteConfirm : RemindersAction
    data object OnDeleteDismiss : RemindersAction
    data object OnEditorTimeClick : RemindersAction
    data class OnEditorTimePicked(val hour: Int, val minute: Int) : RemindersAction
    data class OnEditorDayToggle(val day: DayOfWeek) : RemindersAction
    data object OnEditorSave : RemindersAction
    data object OnEditorDismiss : RemindersAction
    data object OnPickerDismiss : RemindersAction

    /** Sent by the Root composable whenever the screen resumes or a permission answer comes in. */
    data class OnPermissionsChecked(val notificationsAllowed: Boolean, val exactAlarmsAllowed: Boolean) : RemindersAction

    /** The notification prompt was answered (or wasn't needed). Sent after [OnPermissionsChecked]. */
    data object OnNotificationPermissionAnswered : RemindersAction

    /** "Allow" in the precise-reminders dialog; the Root composable also opens the system setting. */
    data object OnPreciseRemindersAllow : RemindersAction
    data object OnPreciseRemindersDismiss : RemindersAction

    /** System settings screens, opened by the Root composable. */
    data object OnOpenNotificationSettingsClick : RemindersAction
    data object OnAllowPreciseRemindersClick : RemindersAction
}

sealed interface RemindersEvent {
    /**
     * The first reminder was created: ask for notification permission if needed (Android 13+),
     * then answer with [RemindersAction.OnNotificationPermissionAnswered].
     */
    data object RequestNotificationPermission : RemindersEvent
    data class ShowMessage(val message: UiText) : RemindersEvent
}

/** Measurement reminders (user story 5, spec FR-018 to FR-018c). */
class RemindersViewModel(
    private val dataSource: ReminderLocalDataSource,
    private val scheduler: ReminderScheduler,
) : ViewModel() {

    private val ui = MutableStateFlow(RemindersState(isLoading = false))

    val state: StateFlow<RemindersState> = combine(dataSource.observeAll(), ui) { reminders, s ->
        s.copy(reminders = reminders.map { it.toReminderUi() }, isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemindersState())

    private val _events = Channel<RemindersEvent>(Channel.BUFFERED)
    val events: Flow<RemindersEvent> = _events.receiveAsFlow()

    fun onAction(action: RemindersAction) {
        when (action) {
            RemindersAction.OnAddClick -> ui.update {
                it.copy(editor = ReminderEditor(id = null, hour = DEFAULT_HOUR, minute = 0, days = DayOfWeek.entries.toSet()))
            }
            is RemindersAction.OnReminderClick -> viewModelScope.launch {
                val r = (dataSource.get(action.id) as? Result.Success)?.data ?: return@launch
                ui.update { it.copy(editor = ReminderEditor(r.id, r.hour, r.minute, r.daysOfWeek)) }
            }
            is RemindersAction.OnToggle -> toggle(action.id, action.enabled)
            is RemindersAction.OnDeleteClick -> ui.update { it.copy(confirmDeleteId = action.id) }
            RemindersAction.OnDeleteDismiss -> ui.update { it.copy(confirmDeleteId = null) }
            RemindersAction.OnDeleteConfirm -> deleteConfirmed()
            RemindersAction.OnEditorTimeClick -> ui.update { it.copy(showTimePicker = true) }
            RemindersAction.OnPickerDismiss -> ui.update { it.copy(showTimePicker = false) }
            is RemindersAction.OnEditorTimePicked -> ui.update {
                it.copy(
                    showTimePicker = false,
                    editor = it.editor?.copy(hour = action.hour, minute = action.minute, errors = emptyList()),
                )
            }
            is RemindersAction.OnEditorDayToggle -> ui.update { s ->
                val editor = s.editor ?: return@update s
                val days = if (action.day in editor.days) editor.days - action.day else editor.days + action.day
                s.copy(editor = editor.copy(days = days, errors = emptyList()))
            }
            RemindersAction.OnEditorDismiss -> ui.update { it.copy(editor = null, showTimePicker = false) }
            RemindersAction.OnEditorSave -> save()
            is RemindersAction.OnPermissionsChecked -> ui.update {
                it.copy(notificationsAllowed = action.notificationsAllowed, exactAlarmsAllowed = action.exactAlarmsAllowed)
            }
            RemindersAction.OnNotificationPermissionAnswered -> ui.update {
                if (!it.awaitingNotificationAnswer) return@update it
                it.copy(
                    awaitingNotificationAnswer = false,
                    // Pointless while notifications are off; the notice explains that instead.
                    showPreciseRemindersDialog = it.notificationsAllowed && !it.exactAlarmsAllowed,
                )
            }
            RemindersAction.OnPreciseRemindersAllow, RemindersAction.OnPreciseRemindersDismiss ->
                ui.update { it.copy(showPreciseRemindersDialog = false) }
            RemindersAction.OnOpenNotificationSettingsClick, RemindersAction.OnAllowPreciseRemindersClick -> Unit
        }
    }

    private fun save() {
        val editor = ui.value.editor ?: return
        val errors = ReminderSchedule.validate(editor.hour, editor.minute, editor.days)
        if (errors.isNotEmpty()) {
            ui.update { it.copy(editor = editor.copy(errors = errors)) }
            return
        }
        viewModelScope.launch {
            val existing = (dataSource.getAll() as? Result.Success)?.data.orEmpty()
            val duplicate = existing.any {
                it.id != editor.id && it.hour == editor.hour && it.minute == editor.minute && it.daysOfWeek == editor.days
            }

            val saved: Reminder? = if (editor.id == null) {
                val draft = Reminder(hour = editor.hour, minute = editor.minute, daysOfWeek = editor.days, enabled = true)
                when (val result = dataSource.add(draft)) {
                    is Result.Success -> draft.copy(id = result.data)
                    is Result.Error -> null.also { _events.send(RemindersEvent.ShowMessage(result.error.toUiText())) }
                }
            } else {
                val updated = existing.firstOrNull { it.id == editor.id }
                    ?.copy(hour = editor.hour, minute = editor.minute, daysOfWeek = editor.days)
                when (val result = updated?.let { dataSource.update(it) }) {
                    is Result.Success -> updated
                    is Result.Error -> null.also { _events.send(RemindersEvent.ShowMessage(result.error.toUiText())) }
                    null -> null
                }
            }
            if (saved == null) return@launch

            scheduler.schedule(saved)
            ui.update { it.copy(editor = null) }
            // FR-018a/FR-018c: ask only when the very first reminder is created.
            if (editor.id == null && existing.isEmpty()) {
                ui.update { it.copy(awaitingNotificationAnswer = true) }
                _events.send(RemindersEvent.RequestNotificationPermission)
            }
            if (duplicate) _events.send(RemindersEvent.ShowMessage(UiText.StringResource(R.string.reminder_duplicate)))
        }
    }

    private fun toggle(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            val reminder = (dataSource.get(id) as? Result.Success)?.data ?: return@launch
            val updated = reminder.copy(enabled = enabled)
            if (dataSource.update(updated) !is Result.Success) return@launch
            if (enabled) scheduler.schedule(updated) else scheduler.cancel(id)
        }
    }

    private fun deleteConfirmed() {
        val id = ui.value.confirmDeleteId ?: return
        ui.update { it.copy(confirmDeleteId = null) }
        viewModelScope.launch {
            val reminder = (dataSource.get(id) as? Result.Success)?.data ?: return@launch
            scheduler.cancel(id)
            dataSource.delete(reminder)
        }
    }

    private companion object {
        const val DEFAULT_HOUR = 8
    }
}

private val WEEKDAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
private val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

private fun formatTime(hour: Int, minute: Int): String =
    LocalTime.of(hour, minute).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

private fun Reminder.toReminderUi() = ReminderUi(
    id = id,
    timeText = formatTime(hour, minute),
    daysText = when (daysOfWeek) {
        DayOfWeek.entries.toSet() -> UiText.StringResource(R.string.reminder_every_day)
        WEEKDAYS -> UiText.StringResource(R.string.reminder_weekdays)
        WEEKEND -> UiText.StringResource(R.string.reminder_weekends)
        else -> UiText.DynamicString(
            daysOfWeek.sorted().joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) },
        )
    },
    enabled = enabled,
)
