package dev.bplog.app.ui.entry

import androidx.compose.runtime.Stable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bplog.app.R
import dev.bplog.app.domain.MeasuredAtDefaults
import dev.bplog.app.domain.PhotoStore
import dev.bplog.app.domain.ReadingError
import dev.bplog.app.domain.ReadingLocalDataSource
import dev.bplog.app.domain.ReadingValidator
import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.model.ReadingInput
import dev.bplog.app.domain.util.Result
import dev.bplog.app.domain.util.asEmptyResult
import dev.bplog.app.ui.util.UiText
import dev.bplog.app.ui.util.toUiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Stable
data class EditReadingState(
    val systolic: String = "",
    val diastolic: String = "",
    val pulse: String = "",
    val measuredAt: Instant,
    val zoneId: ZoneId,
    val arm: Arm? = null,
    val position: Position? = null,
    val note: String = "",
    val errors: List<ReadingError> = emptyList(),
    val isSaving: Boolean = false,
    /** The stored reading being edited; null for a new reading. */
    val original: Reading? = null,
    /** True when editing and the reading's zone differs from the device's current zone. */
    val showZone: Boolean = false,
    val showDatePicker: Boolean = false,
    val showTimePicker: Boolean = false,
    val showDeleteConfirm: Boolean = false,
    /** Photo of the monitor display on the form: the stored one or a new draft (feature 002). */
    val photo: PhotoRef? = null,
    /** The user denied camera access; the form explains how to allow it. */
    val cameraPermissionDenied: Boolean = false,
    /** The full-screen photo viewer is open (user story 2). */
    val showPhotoViewer: Boolean = false,
    /** A chosen image is being stored; Save waits for it (user story 3). */
    val isImportingPhoto: Boolean = false,
    /** The user picked the date or time, so a chosen image must not change it (research P8). */
    val timeChangedByUser: Boolean = false,
) {
    val isEditing: Boolean get() = original != null
    val hasPhoto: Boolean get() = photo != null
    val localDateTime: ZonedDateTime get() = measuredAt.atZone(zoneId)
    val dateText: String get() = localDateTime.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    val timeText: String get() = localDateTime.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    val zoneLabel: UiText? get() = if (showZone) UiText.StringResource(R.string.times_in_zone, listOf(zoneId.id)) else null
    val systolicError: UiText? get() = firstError(SYSTOLIC_ERRORS)
    val diastolicError: UiText? get() = firstError(DIASTOLIC_DISPLAY_ERRORS)
    val pulseError: UiText? get() = firstError(PULSE_ERRORS)
    val timeError: UiText? get() = firstError(TIME_ERRORS)
    val noteSupportingText: UiText
        get() = firstError(NOTE_ERRORS)
            ?: UiText.StringResource(R.string.note_counter, listOf(note.trim().length, ReadingValidator.NOTE_MAX))
    val noteHasError: Boolean get() = errors.any { it is ReadingError.NoteTooLong }

    private fun firstError(kinds: Set<kotlin.reflect.KClass<out ReadingError>>): UiText? =
        errors.firstOrNull { e -> kinds.any { it.isInstance(e) } }?.toUiText()
}

sealed interface EditReadingAction {
    data class OnSystolicChange(val value: String) : EditReadingAction
    data class OnDiastolicChange(val value: String) : EditReadingAction
    data class OnPulseChange(val value: String) : EditReadingAction
    data class OnNoteChange(val value: String) : EditReadingAction

    /** Selects [arm], or clears it if it is already selected. */
    data class OnArmClick(val arm: Arm) : EditReadingAction

    /** Selects [position], or clears it if it is already selected. */
    data class OnPositionClick(val position: Position) : EditReadingAction
    data object OnDateClick : EditReadingAction
    data class OnDatePicked(val date: LocalDate) : EditReadingAction
    data object OnTimeClick : EditReadingAction
    data class OnTimePicked(val hour: Int, val minute: Int) : EditReadingAction
    data object OnPickerDismiss : EditReadingAction
    data object OnSaveClick : EditReadingAction
    data object OnDeleteClick : EditReadingAction
    data object OnDeleteConfirm : EditReadingAction
    data object OnDeleteDismiss : EditReadingAction

    /** The camera screen returned a stored photo (feature 002, research P11). */
    data class OnPhotoCaptured(val photo: PhotoRef) : EditReadingAction
    data object OnCameraPermissionDenied : EditReadingAction
    data object OnPhotoClick : EditReadingAction

    /** The system photo picker returned [uri] (user story 3, research P2). */
    data class OnImagePicked(val uri: String) : EditReadingAction
    data object OnRemovePhotoClick : EditReadingAction

    /** Handled by the Root composable: opens the system photo picker. */
    data object OnChooseImageClick : EditReadingAction
    data object OnViewerDismiss : EditReadingAction

    /** Handled by the Root composable: permission check, then the camera screen. */
    data object OnTakePhotoClick : EditReadingAction
    data object OnOpenSettingsClick : EditReadingAction

    /** Handled by the Root composable (navigation). */
    data object OnBackClick : EditReadingAction
}

sealed interface EditReadingEvent {
    data object Saved : EditReadingEvent

    /** The reading to edit no longer exists (e.g. deleted meanwhile). */
    data object NotFound : EditReadingEvent

    /** The user confirmed deleting; History deletes it and offers "Undo". */
    data class DeleteRequested(val readingId: Long) : EditReadingEvent
    data class ShowError(val message: UiText) : EditReadingEvent

    /** Information, e.g. "Time set from the photo". */
    data class ShowMessage(val message: UiText) : EditReadingEvent
}

/**
 * The reading form: add (user story 1) and edit (user story 2). Editing keeps the reading's
 * id, createdAt and time zone; times are shown and changed in the reading's own zone.
 * Typed values are kept in [SavedStateHandle] so they survive process death.
 *
 * Feature 002: the form can hold a photo of the monitor display. With a photo every value is
 * optional. A new photo is a draft until saved; drafts are deleted when replaced or when the
 * form is left without saving (specs/002-reading-photo data-model.md "Lifecycle (additions)").
 */
class EditReadingViewModel(
    private val savedStateHandle: SavedStateHandle,
    readingId: Long?,
    private val dataSource: ReadingLocalDataSource,
    private val clock: () -> Instant,
    zone: () -> ZoneId,
    private val photoStore: PhotoStore,
    /** Outlives this ViewModel, so a draft photo can still be deleted in [onCleared]. */
    private val cleanupScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : ViewModel() {

    private val _state = MutableStateFlow(EditReadingState(measuredAt = clock(), zoneId = zone()))
    val state: StateFlow<EditReadingState> = _state.asStateFlow()

    private val _events = Channel<EditReadingEvent>(Channel.BUFFERED)
    val events: Flow<EditReadingEvent> = _events.receiveAsFlow()

    private var saved = false

    init {
        if (readingId == null) {
            _state.update { it.withDraft() }
        } else {
            viewModelScope.launch {
                when (val result = dataSource.get(readingId)) {
                    is Result.Error -> _events.send(EditReadingEvent.NotFound)
                    is Result.Success -> {
                        val reading = result.data
                        _state.update {
                            it.copy(
                                systolic = reading.systolic?.toString().orEmpty(),
                                diastolic = reading.diastolic?.toString().orEmpty(),
                                pulse = reading.pulse?.toString().orEmpty(),
                                measuredAt = reading.measuredAt,
                                zoneId = reading.zoneId,
                                arm = reading.arm,
                                position = reading.position,
                                note = reading.note.orEmpty(),
                                original = reading,
                                photo = reading.photo,
                                showZone = reading.zoneId.normalized() != zone().normalized(),
                            ).withDraft()
                        }
                    }
                }
            }
        }
    }

    fun onAction(action: EditReadingAction) {
        when (action) {
            is EditReadingAction.OnSystolicChange -> updateForm {
                copy(systolic = action.value.digitsOnly(), errors = errors.without(SYSTOLIC_ERRORS))
            }
            is EditReadingAction.OnDiastolicChange -> updateForm {
                copy(diastolic = action.value.digitsOnly(), errors = errors.without(DIASTOLIC_ERRORS))
            }
            is EditReadingAction.OnPulseChange -> updateForm {
                copy(pulse = action.value.digitsOnly(), errors = errors.without(PULSE_ERRORS))
            }
            is EditReadingAction.OnNoteChange -> updateForm {
                copy(note = action.value, errors = errors.without(NOTE_ERRORS))
            }
            is EditReadingAction.OnArmClick -> updateForm {
                copy(arm = if (arm == action.arm) null else action.arm)
            }
            is EditReadingAction.OnPositionClick -> updateForm {
                copy(position = if (position == action.position) null else action.position)
            }
            EditReadingAction.OnDateClick -> _state.update { it.copy(showDatePicker = true) }
            EditReadingAction.OnTimeClick -> _state.update { it.copy(showTimePicker = true) }
            EditReadingAction.OnPickerDismiss -> _state.update { it.copy(showDatePicker = false, showTimePicker = false) }
            is EditReadingAction.OnDatePicked -> updateForm {
                copy(
                    measuredAt = ZonedDateTime.of(action.date, localDateTime.toLocalTime(), zoneId).toInstant(),
                    errors = errors.without(TIME_ERRORS),
                    showDatePicker = false,
                    timeChangedByUser = true,
                )
            }
            is EditReadingAction.OnTimePicked -> updateForm {
                copy(
                    measuredAt = ZonedDateTime.of(localDateTime.toLocalDate(), LocalTime.of(action.hour, action.minute), zoneId)
                        .toInstant(),
                    errors = errors.without(TIME_ERRORS),
                    showTimePicker = false,
                    timeChangedByUser = true,
                )
            }
            EditReadingAction.OnSaveClick -> save()
            EditReadingAction.OnDeleteClick -> _state.update { it.copy(showDeleteConfirm = it.isEditing) }
            EditReadingAction.OnDeleteDismiss -> _state.update { it.copy(showDeleteConfirm = false) }
            EditReadingAction.OnDeleteConfirm -> {
                _state.update { it.copy(showDeleteConfirm = false) }
                val id = _state.value.original?.id ?: return
                viewModelScope.launch { _events.send(EditReadingEvent.DeleteRequested(id)) }
            }
            is EditReadingAction.OnPhotoCaptured -> setPhoto(action.photo)
            is EditReadingAction.OnImagePicked -> importPicked(action.uri)
            EditReadingAction.OnRemovePhotoClick -> removePhoto()
            EditReadingAction.OnCameraPermissionDenied -> _state.update { it.copy(cameraPermissionDenied = true) }
            EditReadingAction.OnPhotoClick -> _state.update { it.copy(showPhotoViewer = it.photo != null) }
            EditReadingAction.OnViewerDismiss -> _state.update { it.copy(showPhotoViewer = false) }
            EditReadingAction.OnTakePhotoClick, EditReadingAction.OnChooseImageClick,
            EditReadingAction.OnOpenSettingsClick, EditReadingAction.OnBackClick -> Unit
        }
    }

    /** Puts [photo] on the form; a previous draft photo is deleted. */
    private fun setPhoto(photo: PhotoRef) {
        val previous = _state.value.photo
        updateForm {
            copy(
                photo = photo,
                cameraPermissionDenied = false,
                // Values became optional, so "required" errors no longer apply.
                errors = errors.filterNot {
                    it is ReadingError.SystolicRequired || it is ReadingError.DiastolicRequired
                },
            )
        }
        if (previous != null && previous != photo) deleteIfDraft(previous)
    }

    /**
     * Stores a chosen image. For a new reading whose time the user hasn't picked, the time is
     * set to when the image was taken (research P8). Editing never changes the time.
     */
    private fun importPicked(uri: String) {
        if (_state.value.isImportingPhoto) return
        _state.update { it.copy(isImportingPhoto = true) }
        viewModelScope.launch {
            when (val result = photoStore.import(uri)) {
                is Result.Success -> {
                    _state.update { it.copy(isImportingPhoto = false) }
                    setPhoto(result.data.photo)
                    val s = _state.value
                    if (!s.isEditing && !s.timeChangedByUser) {
                        val taken = MeasuredAtDefaults.fromImage(
                            result.data.exifDateTime, result.data.exifOffset, s.zoneId, clock(),
                        )
                        if (taken != s.measuredAt) {
                            updateForm { copy(measuredAt = taken, errors = errors.without(TIME_ERRORS)) }
                            _events.send(EditReadingEvent.ShowMessage(UiText.StringResource(R.string.photo_time_set)))
                        }
                    }
                }
                is Result.Error -> {
                    _state.update { it.copy(isImportingPhoto = false) }
                    _events.send(EditReadingEvent.ShowError(result.error.toUiText()))
                }
            }
        }
    }

    /** Blocked unless both values are filled in (FR-008); a stored photo goes only on save. */
    private fun removePhoto() {
        val s = _state.value
        val photo = s.photo ?: return
        val input = ReadingInput(s.systolic, s.diastolic, s.pulse, s.measuredAt, s.note, hasPhoto = true)
        if (!ReadingValidator.canRemovePhoto(input)) {
            viewModelScope.launch {
                _events.send(EditReadingEvent.ShowMessage(UiText.StringResource(R.string.photo_remove_blocked)))
            }
            return
        }
        updateForm { copy(photo = null, showPhotoViewer = false) }
        deleteIfDraft(photo)
    }

    /** Deletes [photo] unless it belongs to the stored reading being edited. */
    private fun deleteIfDraft(photo: PhotoRef) {
        if (photo == _state.value.original?.photo) return
        viewModelScope.launch { photoStore.delete(photo) }
    }

    override fun onCleared() {
        // Leaving without saving: a draft photo must not stay behind (research P9).
        val draft = _state.value.photo
        if (!saved && draft != null && draft != _state.value.original?.photo) {
            cleanupScope.launch { photoStore.delete(draft) }
        }
    }

    private fun save() {
        val s = _state.value
        if (s.isSaving || saved || s.isImportingPhoto) return

        val now = clock()
        val errors = ReadingValidator.validate(
            ReadingInput(s.systolic, s.diastolic, s.pulse, s.measuredAt, s.note, hasPhoto = s.hasPhoto),
            now,
        )
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors) }
            return
        }

        val reading = Reading(
            id = s.original?.id ?: 0,
            // Blank only when there is a photo (validated above).
            systolic = s.systolic.trim().toIntOrNull(),
            diastolic = s.diastolic.trim().toIntOrNull(),
            pulse = s.pulse.trim().takeIf { it.isNotEmpty() }?.toInt(),
            measuredAt = s.measuredAt,
            zoneId = s.zoneId,
            arm = s.arm,
            position = s.position,
            note = s.note.trim().takeIf { it.isNotEmpty() },
            createdAt = s.original?.createdAt ?: now,
            updatedAt = now,
            photo = s.photo,
        )

        _state.update { it.copy(isSaving = true, errors = emptyList()) }
        viewModelScope.launch {
            val result = if (s.isEditing) dataSource.update(reading) else dataSource.add(reading).asEmptyResult()
            when (result) {
                is Result.Success -> {
                    saved = true
                    clearDraft()
                    // The stored reading no longer uses a replaced or removed photo.
                    val oldPhoto = s.original?.photo
                    if (oldPhoto != null && oldPhoto != s.photo) photoStore.delete(oldPhoto)
                    _state.update { it.copy(isSaving = false) }
                    _events.send(EditReadingEvent.Saved)
                }
                is Result.Error -> {
                    _state.update { it.copy(isSaving = false) }
                    _events.send(EditReadingEvent.ShowError(result.error.toUiText()))
                }
            }
        }
    }

    // --- Draft kept across process death (only the typed values, not errors or dialogs) ---

    private inline fun updateForm(crossinline change: EditReadingState.() -> EditReadingState) {
        _state.update { it.change() }
        saveDraft(_state.value)
    }

    private fun saveDraft(s: EditReadingState) {
        savedStateHandle[KEY_DRAFT] = true
        savedStateHandle[KEY_SYSTOLIC] = s.systolic
        savedStateHandle[KEY_DIASTOLIC] = s.diastolic
        savedStateHandle[KEY_PULSE] = s.pulse
        savedStateHandle[KEY_NOTE] = s.note
        savedStateHandle[KEY_MEASURED_AT] = s.measuredAt.toEpochMilli()
        savedStateHandle[KEY_ARM] = s.arm?.name
        savedStateHandle[KEY_POSITION] = s.position?.name
        savedStateHandle[KEY_PHOTO] = s.photo?.fileName
        savedStateHandle[KEY_TIME_CHANGED] = s.timeChangedByUser
    }

    private fun EditReadingState.withDraft(): EditReadingState {
        if (savedStateHandle.get<Boolean>(KEY_DRAFT) != true) return this
        return copy(
            systolic = savedStateHandle[KEY_SYSTOLIC] ?: systolic,
            diastolic = savedStateHandle[KEY_DIASTOLIC] ?: diastolic,
            pulse = savedStateHandle[KEY_PULSE] ?: pulse,
            note = savedStateHandle[KEY_NOTE] ?: note,
            measuredAt = savedStateHandle.get<Long>(KEY_MEASURED_AT)?.let(Instant::ofEpochMilli) ?: measuredAt,
            arm = savedStateHandle.get<String>(KEY_ARM)?.let(Arm::valueOf),
            position = savedStateHandle.get<String>(KEY_POSITION)?.let(Position::valueOf),
            photo = PhotoRef.parse(savedStateHandle[KEY_PHOTO]),
            timeChangedByUser = savedStateHandle[KEY_TIME_CHANGED] ?: false,
        )
    }

    private fun clearDraft() {
        listOf(KEY_DRAFT, KEY_SYSTOLIC, KEY_DIASTOLIC, KEY_PULSE, KEY_NOTE, KEY_MEASURED_AT, KEY_ARM, KEY_POSITION, KEY_PHOTO, KEY_TIME_CHANGED)
            .forEach { savedStateHandle.remove<Any>(it) }
    }

    private companion object {
        const val MAX_DIGITS = 3
        const val KEY_DRAFT = "draft"
        const val KEY_SYSTOLIC = "draft_systolic"
        const val KEY_DIASTOLIC = "draft_diastolic"
        const val KEY_PULSE = "draft_pulse"
        const val KEY_NOTE = "draft_note"
        const val KEY_MEASURED_AT = "draft_measured_at"
        const val KEY_ARM = "draft_arm"
        const val KEY_POSITION = "draft_position"
        const val KEY_PHOTO = "draft_photo"
        const val KEY_TIME_CHANGED = "draft_time_changed"

        fun String.digitsOnly(): String = filter { it.isDigit() }.take(MAX_DIGITS)

        fun List<ReadingError>.without(kinds: Set<kotlin.reflect.KClass<out ReadingError>>) =
            filterNot { error -> kinds.any { it.isInstance(error) } }
    }
}

private val SYSTOLIC_ERRORS = setOf(
    ReadingError.SystolicRequired::class,
    ReadingError.SystolicOutOfRange::class,
    ReadingError.SystolicNotAboveDiastolic::class,
)
private val DIASTOLIC_ERRORS = setOf(
    ReadingError.DiastolicRequired::class,
    ReadingError.DiastolicOutOfRange::class,
    ReadingError.SystolicNotAboveDiastolic::class,
)

/** The "systolic not above diastolic" error clears on either field but is shown under systolic only. */
private val DIASTOLIC_DISPLAY_ERRORS = setOf(
    ReadingError.DiastolicRequired::class,
    ReadingError.DiastolicOutOfRange::class,
)
private val PULSE_ERRORS = setOf(ReadingError.PulseOutOfRange::class)
private val TIME_ERRORS = setOf(ReadingError.MeasuredInFuture::class)
private val NOTE_ERRORS = setOf(ReadingError.NoteTooLong::class)
