package dev.bplog.app.ui.entry

import androidx.compose.ui.semantics.contentDescription
import android.text.format.DateFormat
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.core.content.ContextCompat
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.ui.components.PhotoImage
import dev.bplog.app.ui.components.PhotoViewerDialog
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
    onTakePhoto: () -> Unit = {},
    /** File name of a photo just returned by the camera screen; null when none. */
    capturedPhoto: String? = null,
    onCapturedPhotoHandled: () -> Unit = {},
    /** Called once when the form is first shown; ends the splash on the reminder path (005 S7). */
    onContentReady: () -> Unit = {},
    viewModel: EditReadingViewModel = viewModel(factory = AppViewModelFactory.Default),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { onContentReady() }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }

    // Camera access is asked for only when the user taps "Take photo" (FR-018, research P11).
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onTakePhoto() else viewModel.onAction(EditReadingAction.OnCameraPermissionDenied)
    }

    // Photo Picker: one image, no media permission (research P2).
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.onAction(EditReadingAction.OnImagePicked(uri.toString()))
    }

    LaunchedEffect(capturedPhoto) {
        if (capturedPhoto != null) {
            PhotoRef.parse(capturedPhoto)?.let { viewModel.onAction(EditReadingAction.OnPhotoCaptured(it)) }
            onCapturedPhotoHandled()
        }
    }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            EditReadingEvent.Saved -> onSaved()
            EditReadingEvent.NotFound -> onBack()
            is EditReadingEvent.DeleteRequested -> onDeleteRequested(event.readingId)
            is EditReadingEvent.ShowError -> scope.launch {
                snackbarHostState.showSnackbar(event.message.asString(context))
            }
            is EditReadingEvent.ShowMessage -> scope.launch {
                snackbarHostState.showSnackbar(event.message.asString(context))
            }
        }
    }

    EditReadingScreen(
        state = state,
        hasCamera = hasCamera,
        snackbarHostState = snackbarHostState,
        onAction = { action ->
            when (action) {
                EditReadingAction.OnBackClick -> onBack()
                EditReadingAction.OnTakePhotoClick -> {
                    keyboard?.hide()
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) onTakePhoto() else cameraPermission.launch(Manifest.permission.CAMERA)
                }
                EditReadingAction.OnChooseImageClick -> {
                    keyboard?.hide()
                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                EditReadingAction.OnOpenSettingsClick -> context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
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
    hasCamera: Boolean = true,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val systolicFocus = remember { FocusRequester() }
    // Jump straight into typing for a new, empty reading. When editing or after a restored draft,
    // let the user read first (focusing would put the cursor before the existing text).
    // Only the first time the form opens: coming back from the camera must not pop up the
    // keyboard over the photo the user wants to read (feature 002).
    var autoFocusDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!autoFocusDone && !state.isEditing && state.systolic.isEmpty() && !state.hasPhoto) {
            systolicFocus.requestFocus()
        }
        autoFocusDone = true
    }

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
                        enabled = !state.isSaving && !state.isImportingPhoto,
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
            PhotoSection(state = state, hasCamera = hasCamera, onAction = onAction)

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

/**
 * Photo of the monitor display (specs/002-reading-photo contracts/ui-navigation.md "Edit form").
 * Without a photo: "Take photo". With one: the preview, "Retake" and the note that every field
 * is optional.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun PhotoSection(state: EditReadingState, hasCamera: Boolean, onAction: (EditReadingAction) -> Unit) {
    val photo = state.photo
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (photo != null) {
            val description = stringResource(R.string.photo_description, "${state.dateText} ${state.timeText}")
            PhotoImage(
                photo = photo,
                contentDescription = description,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClickLabel = stringResource(R.string.photo_open)) {
                        onAction(EditReadingAction.OnPhotoClick)
                    }
                    .testTag(TestTags.PHOTO_PREVIEW),
            )
            if (state.showPhotoViewer) {
                PhotoViewerDialog(
                    photo = photo,
                    contentDescription = description,
                    onDismiss = { onAction(EditReadingAction.OnViewerDismiss) },
                )
            }
            Text(
                text = stringResource(R.string.photo_all_optional),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.isImportingPhoto) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) { CircularProgressIndicator() }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hasCamera) {
                OutlinedButton(
                    onClick = { onAction(EditReadingAction.OnTakePhotoClick) },
                    enabled = !state.isImportingPhoto,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(TestTags.TAKE_PHOTO),
                ) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null)
                    Text(
                        stringResource(if (photo == null) R.string.photo_take else R.string.photo_retake),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            OutlinedButton(
                onClick = { onAction(EditReadingAction.OnChooseImageClick) },
                enabled = !state.isImportingPhoto,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(TestTags.CHOOSE_IMAGE),
            ) {
                Icon(Icons.Outlined.Image, contentDescription = null)
                Text(stringResource(R.string.photo_choose), modifier = Modifier.padding(start = 8.dp))
            }
            if (photo != null) {
                OutlinedButton(
                    onClick = { onAction(EditReadingAction.OnRemovePhotoClick) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(TestTags.REMOVE_PHOTO),
                ) {
                    Icon(Icons.Outlined.HideImage, contentDescription = null)
                    Text(stringResource(R.string.photo_remove), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        if (state.cameraPermissionDenied) {
            Text(
                text = stringResource(R.string.camera_permission_denied),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = { onAction(EditReadingAction.OnOpenSettingsClick) }) {
                Text(stringResource(R.string.action_open_settings))
            }
        }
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

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun EditReadingScreenPhotoPreview() {
    BpLogTheme(dynamicColor = false) {
        EditReadingScreen(
            state = EditReadingState(
                measuredAt = Instant.parse("2026-11-30T20:10:00Z"),
                zoneId = ZoneId.of("Europe/Berlin"),
                photo = PhotoRef("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg"),
            ),
            onAction = {},
        )
    }
}
