package dev.bplog.app.ui.entry

import androidx.compose.ui.semantics.contentDescription
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.bplog.app.R
import dev.bplog.app.domain.ReadingError
import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.Position
import dev.bplog.app.ui.AppViewModelFactory
import dev.bplog.app.ui.TestTags
import dev.bplog.app.ui.components.ConfirmDialog
import dev.bplog.app.ui.components.NumberField
import dev.bplog.app.ui.components.PastDatePickerDialog
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.ObserveAsEvents
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Add or edit a reading (user stories 1–2, contracts/ui-navigation.md). Holds the ViewModel,
 * handles its events and navigation; [EditReadingScreen] only renders.
 */
@Composable
fun EditReadingRoot(
    onSaved: () -> Unit,
    onBack: () -> Unit,
    onDeleteRequested: (Long) -> Unit,
    viewModel: EditReadingViewModel = viewModel(factory = AppViewModelFactory.Default),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            EditReadingEvent.Saved -> onSaved()
            EditReadingEvent.NotFound -> onBack()
            is EditReadingEvent.DeleteRequested -> onDeleteRequested(event.readingId)
            is EditReadingEvent.ShowError -> scope.launch {
                snackbarHostState.showSnackbar(event.message.asString(context))
            }
        }
    }

    EditReadingScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onAction = { action ->
            when (action) {
                EditReadingAction.OnBackClick -> onBack()
                else -> viewModel.onAction(action)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditReadingScreen(
    state: EditReadingState,
    onAction: (EditReadingAction) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val systolicFocus = remember { FocusRequester() }
    // Jump straight into typing for a new, empty reading. When editing or after a restored draft,
    // let the user read first (focusing would put the cursor before the existing text).
    LaunchedEffect(Unit) { if (!state.isEditing && state.systolic.isEmpty()) systolicFocus.requestFocus() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(if (state.isEditing) R.string.edit_reading_title else R.string.add_reading_title),
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { onAction(EditReadingAction.OnBackClick) }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (state.isEditing) {
                        IconButton(onClick = { onAction(EditReadingAction.OnDeleteClick) }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_reading))
                        }
                    }
                    TextButton(
                        onClick = { onAction(EditReadingAction.OnSaveClick) },
                        enabled = !state.isSaving,
                        modifier = Modifier.testTag(TestTags.SAVE),
                    ) { Text(stringResource(R.string.action_save)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NumberField(
                value = state.systolic,
                onValueChange = { onAction(EditReadingAction.OnSystolicChange(it)) },
                label = stringResource(R.string.field_systolic),
                error = state.systolicError?.asString(),
                imeAction = ImeAction.Next,
                modifier = Modifier
                    .focusRequester(systolicFocus)
                    .testTag(TestTags.FIELD_SYSTOLIC),
            )
            NumberField(
                value = state.diastolic,
                onValueChange = { onAction(EditReadingAction.OnDiastolicChange(it)) },
                label = stringResource(R.string.field_diastolic),
                error = state.diastolicError?.asString(),
                imeAction = ImeAction.Next,
                modifier = Modifier.testTag(TestTags.FIELD_DIASTOLIC),
            )
            NumberField(
                value = state.pulse,
                onValueChange = { onAction(EditReadingAction.OnPulseChange(it)) },
                label = stringResource(R.string.field_pulse),
                error = state.pulseError?.asString(),
                imeAction = ImeAction.Done,
                modifier = Modifier.testTag(TestTags.FIELD_PULSE),
            )

            SectionLabel(stringResource(R.string.field_measured_at))
            val dateDescription = stringResource(R.string.label_value, stringResource(R.string.field_date), state.dateText)
            val timeDescription = stringResource(R.string.label_value, stringResource(R.string.field_time), state.timeText)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onAction(EditReadingAction.OnDateClick) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(TestTags.PICK_DATE)
                        .semantics { contentDescription = dateDescription },
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                    Text(state.dateText, modifier = Modifier.padding(start = 8.dp))
                }
                OutlinedButton(
                    onClick = { onAction(EditReadingAction.OnTimeClick) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(TestTags.PICK_TIME)
                        .semantics { contentDescription = timeDescription },
                ) {
                    Icon(Icons.Filled.Schedule, contentDescription = null)
                    Text(state.timeText, modifier = Modifier.padding(start = 8.dp))
                }
            }
            state.zoneLabel?.let {
                Text(it.asString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.timeError?.asString()?.let { timeError ->
                Text(
                    text = timeError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.semantics { error(timeError) },
                )
            }

            SectionLabel(stringResource(R.string.field_arm))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Arm.entries.forEach { arm ->
                    OptionChip(armLabel(arm), state.arm == arm) { onAction(EditReadingAction.OnArmClick(arm)) }
                }
            }

            SectionLabel(stringResource(R.string.field_position))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Position.entries.forEach { position ->
                    OptionChip(positionLabel(position), state.position == position) {
                        onAction(EditReadingAction.OnPositionClick(position))
                    }
                }
            }

            val noteText = state.noteSupportingText.asString()
            OutlinedTextField(
                value = state.note,
                onValueChange = { onAction(EditReadingAction.OnNoteChange(it)) },
                label = { Text(stringResource(R.string.field_note)) },
                isError = state.noteHasError,
                supportingText = { Text(noteText) },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TestTags.FIELD_NOTE)
                    .semantics { if (state.noteHasError) error(noteText) },
            )
        }
    }

    if (state.showDeleteConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.delete_reading_confirm_title),
            message = stringResource(R.string.delete_reading_confirm_message),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { onAction(EditReadingAction.OnDeleteConfirm) },
            onDismiss = { onAction(EditReadingAction.OnDeleteDismiss) },
        )
    }
    if (state.showDatePicker) {
        PastDatePickerDialog(
            initial = state.localDateTime.toLocalDate(),
            today = LocalDate.now(state.zoneId),
            onConfirm = { onAction(EditReadingAction.OnDatePicked(it)) },
            onDismiss = { onAction(EditReadingAction.OnPickerDismiss) },
        )
    }
    if (state.showTimePicker) {
        ReadingTimePicker(
            initialHour = state.localDateTime.hour,
            initialMinute = state.localDateTime.minute,
            onConfirm = { h, m -> onAction(EditReadingAction.OnTimePicked(h, m)) },
            onDismiss = { onAction(EditReadingAction.OnPickerDismiss) },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .padding(top = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

@Composable
private fun armLabel(arm: Arm): String = when (arm) {
    Arm.LEFT -> stringResource(R.string.arm_left)
    Arm.RIGHT -> stringResource(R.string.arm_right)
}

@Composable
private fun positionLabel(position: Position): String = when (position) {
    Position.SITTING -> stringResource(R.string.position_sitting)
    Position.STANDING -> stringResource(R.string.position_standing)
    Position.LYING -> stringResource(R.string.position_lying)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReadingTimePicker(
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.field_time)) },
        text = { TimePicker(state = pickerState) },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun EditReadingScreenPreview() {
    BpLogTheme(dynamicColor = false) {
        EditReadingScreen(
            state = EditReadingState(
                systolic = "142",
                diastolic = "150",
                pulse = "72",
                measuredAt = Instant.parse("2026-11-28T07:42:00Z"),
                zoneId = ZoneId.of("Europe/Berlin"),
                arm = Arm.LEFT,
                position = Position.SITTING,
                note = "After coffee",
                errors = listOf(ReadingError.SystolicNotAboveDiastolic),
            ),
            onAction = {},
        )
    }
}
