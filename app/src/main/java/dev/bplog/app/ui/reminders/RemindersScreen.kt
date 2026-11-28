package dev.bplog.app.ui.reminders

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.bplog.app.R
import dev.bplog.app.reminders.ReminderNotifications
import dev.bplog.app.ui.AppViewModelFactory
import dev.bplog.app.ui.TestTags
import dev.bplog.app.ui.components.ConfirmDialog
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.ObserveAsEvents
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.format.TextStyle

/**
 * Reminders (user story 5). Holds the ViewModel and does the platform work: asking for the
 * notification permission, checking permission state on resume, and opening system settings.
 * [RemindersScreen] only renders.
 */
@Composable
fun RemindersRoot(viewModel: RemindersViewModel = viewModel(factory = AppViewModelFactory.Default)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun reportPermissions() = viewModel.onAction(
        RemindersAction.OnPermissionsChecked(
            notificationsAllowed = ReminderNotifications.canPost(context),
            exactAlarmsAllowed = context.canScheduleExactAlarms(),
        ),
    )

    // Re-check whenever the user comes back, e.g. from the settings screens.
    LifecycleResumeEffect(Unit) {
        reportPermissions()
        onPauseOrDispose { }
    }

    fun notificationPromptAnswered() {
        reportPermissions()
        viewModel.onAction(RemindersAction.OnNotificationPermissionAnswered)
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationPromptAnswered()
    }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            RemindersEvent.RequestNotificationPermission ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !ReminderNotifications.canPost(context)) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    notificationPromptAnswered()
                }
            is RemindersEvent.ShowMessage -> scope.launch { snackbarHostState.showSnackbar(event.message.asString(context)) }
        }
    }

    RemindersScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onAction = { action ->
            when (action) {
                RemindersAction.OnOpenNotificationSettingsClick -> context.openNotificationSettings()
                RemindersAction.OnAllowPreciseRemindersClick -> context.openExactAlarmSettings()
                RemindersAction.OnPreciseRemindersAllow -> {
                    viewModel.onAction(action)
                    context.openExactAlarmSettings()
                }
                else -> viewModel.onAction(action)
            }
        },
    )
}

private fun Context.canScheduleExactAlarms(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S || getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

private fun Context.openNotificationSettings() {
    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
}

private fun Context.openExactAlarmSettings() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", packageName, null)))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    state: RemindersState,
    onAction: (RemindersAction) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.reminders_title), modifier = Modifier.semantics { heading() }) }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAction(RemindersAction.OnAddClick) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.reminder_add)) },
                modifier = Modifier.testTag(TestTags.ADD_REMINDER),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            state.isLoading -> Unit
            state.isEmpty -> EmptyReminders(Modifier.padding(padding))
            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                if (state.showNotificationsOffNotice) {
                    item(key = "notice_notifications") {
                        Notice(
                            text = stringResource(R.string.reminder_notice_notifications_off),
                            action = stringResource(R.string.reminder_open_settings),
                            onAction = { onAction(RemindersAction.OnOpenNotificationSettingsClick) },
                        )
                    }
                }
                if (state.showExactAlarmNotice) {
                    item(key = "notice_exact") {
                        Notice(
                            text = stringResource(R.string.reminder_notice_may_be_late),
                            action = stringResource(R.string.reminder_allow_precise),
                            onAction = { onAction(RemindersAction.OnAllowPreciseRemindersClick) },
                        )
                    }
                }
                items(state.reminders, key = { it.id }) { reminder ->
                    ReminderRow(reminder, onAction)
                    HorizontalDivider()
                }
            }
        }
    }

    state.editor?.let { editor -> ReminderEditorDialog(editor, onAction) }
    if (state.showTimePicker && state.editor != null) {
        ReminderTimePicker(state.editor.hour, state.editor.minute, onAction)
    }
    if (state.showPreciseRemindersDialog) {
        AlertDialog(
            onDismissRequest = { onAction(RemindersAction.OnPreciseRemindersDismiss) },
            title = { Text(stringResource(R.string.reminder_precise_title)) },
            text = { Text(stringResource(R.string.reminder_precise_message)) },
            confirmButton = {
                TextButton(onClick = { onAction(RemindersAction.OnPreciseRemindersAllow) }) {
                    Text(stringResource(R.string.reminder_precise_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(RemindersAction.OnPreciseRemindersDismiss) }) {
                    Text(stringResource(R.string.reminder_precise_not_now))
                }
            },
        )
    }
    if (state.confirmDeleteId != null) {
        ConfirmDialog(
            title = stringResource(R.string.reminder_delete_title),
            message = stringResource(R.string.reminder_delete_message),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { onAction(RemindersAction.OnDeleteConfirm) },
            onDismiss = { onAction(RemindersAction.OnDeleteDismiss) },
        )
    }
}

@Composable
private fun Notice(text: String, action: String, onAction: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onAction, modifier = Modifier.align(Alignment.End)) { Text(action) }
        }
    }
}

@Composable
private fun ReminderRow(reminder: ReminderUi, onAction: (RemindersAction) -> Unit) {
    val days = reminder.daysText.asString()
    val switchDescription = stringResource(R.string.reminder_switch_description, reminder.timeText, days)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClickLabel = stringResource(R.string.reminder_edit)) {
                    onAction(RemindersAction.OnReminderClick(reminder.id))
                }
                .testTag(TestTags.REMINDER_ROW)
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(reminder.timeText, style = MaterialTheme.typography.headlineSmall)
            Text(days, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = reminder.enabled,
            onCheckedChange = { onAction(RemindersAction.OnToggle(reminder.id, it)) },
            modifier = Modifier
                .testTag(TestTags.REMINDER_SWITCH)
                .semantics { contentDescription = switchDescription },
        )
        IconButton(
            onClick = { onAction(RemindersAction.OnDeleteClick(reminder.id)) },
            modifier = Modifier
                .padding(end = 4.dp)
                .testTag(TestTags.DELETE_REMINDER),
        ) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = stringResource(R.string.reminder_delete_description, reminder.timeText),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderEditorDialog(editor: ReminderEditor, onAction: (RemindersAction) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAction(RemindersAction.OnEditorDismiss) },
        title = { Text(stringResource(if (editor.isNew) R.string.reminder_new else R.string.reminder_edit)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val timeDescription = stringResource(R.string.label_value, stringResource(R.string.field_time), editor.timeText)
                OutlinedButton(
                    onClick = { onAction(RemindersAction.OnEditorTimeClick) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = timeDescription },
                ) {
                    Icon(Icons.Filled.Schedule, contentDescription = null)
                    Text(editor.timeText, modifier = Modifier.padding(start = 8.dp))
                }
                Text(
                    stringResource(R.string.reminder_days),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                val locale = LocalConfiguration.current.locales[0]
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayOfWeek.entries.forEach { day ->
                        FilterChip(
                            selected = day in editor.days,
                            onClick = { onAction(RemindersAction.OnEditorDayToggle(day)) },
                            label = { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = day.getDisplayName(TextStyle.FULL, locale) },
                        )
                    }
                }
                editor.daysError?.asString()?.let { message ->
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.semantics { error(message) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAction(RemindersAction.OnEditorSave) },
                modifier = Modifier.testTag(TestTags.REMINDER_SAVE),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = { onAction(RemindersAction.OnEditorDismiss) }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimePicker(hour: Int, minute: Int, onAction: (RemindersAction) -> Unit) {
    val context = LocalContext.current
    val pickerState = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = DateFormat.is24HourFormat(context))
    AlertDialog(
        onDismissRequest = { onAction(RemindersAction.OnPickerDismiss) },
        title = { Text(stringResource(R.string.field_time)) },
        text = { TimePicker(state = pickerState) },
        confirmButton = {
            TextButton(onClick = { onAction(RemindersAction.OnEditorTimePicked(pickerState.hour, pickerState.minute)) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(RemindersAction.OnPickerDismiss) }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun EmptyReminders(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text(
            stringResource(R.string.reminders_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(R.string.reminders_empty_body), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

@Preview(showBackground = true)
@Composable
private fun RemindersScreenPreview() {
    BpLogTheme(dynamicColor = false) {
        RemindersScreen(
            state = RemindersState(
                reminders = listOf(
                    ReminderUi(1, "7:30 AM", UiText.DynamicString("Every day"), enabled = true),
                    ReminderUi(2, "9:00 PM", UiText.DynamicString("Mon, Tue, Wed, Thu, Fri"), enabled = false),
                ),
                isLoading = false,
                exactAlarmsAllowed = false,
            ),
            onAction = {},
        )
    }
}
