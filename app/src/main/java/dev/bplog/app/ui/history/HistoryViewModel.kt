package dev.bplog.app.ui.history

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bplog.app.R
import dev.bplog.app.domain.PhotoStore
import dev.bplog.app.domain.ReadingLocalDataSource
import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.util.Result
import dev.bplog.app.ui.util.UiText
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
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** One row of the history list, ready to display. */
data class HistoryItemUi(
    val id: Long,
    /** Local date and time in the reading's own zone, e.g. "Nov 28, 2026, 2:53 PM". */
    val dateText: String,
    /** [dateText], plus the zone when it differs from the device's current zone. */
    val dateLabel: UiText,
    /** Null when not entered (photo readings, feature 002). */
    val systolic: Int?,
    val diastolic: Int?,
    val pulse: Int?,
    /** Null unless both values are present (FR-013). */
    val category: BpCategory?,
    val recordedInOtherZone: Boolean,
    val hasPhoto: Boolean = false,
) {
    val hasValues: Boolean get() = systolic != null && diastolic != null
}

@Stable
data class HistoryState(
    val items: List<HistoryItemUi> = emptyList(),
    val isLoading: Boolean = true,
    /** Reading waiting for delete confirmation; null when no dialog is open. */
    val confirmDeleteId: Long? = null,
    val isMenuOpen: Boolean = false,
) {
    val isEmpty: Boolean get() = !isLoading && items.isEmpty()
}

sealed interface HistoryAction {
    /** Navigation, handled by the Root composable. */
    data object OnAddClick : HistoryAction
    data class OnReadingClick(val id: Long) : HistoryAction

    data class OnDeleteClick(val id: Long) : HistoryAction
    data object OnDeleteConfirm : HistoryAction
    data object OnDeleteDismiss : HistoryAction

    /** Delete without asking (already confirmed on the edit screen). */
    data class DeleteReading(val id: Long) : HistoryAction
    data class OnUndoClick(val id: Long) : HistoryAction

    /** The "Undo" snackbar for reading [id] ended without Undo. */
    data class OnUndoTimeout(val id: Long) : HistoryAction
    data object OnMenuClick : HistoryAction
    data object OnMenuDismiss : HistoryAction
    data object OnAboutClick : HistoryAction
    data object OnExportClick : HistoryAction
    data object OnBackupClick : HistoryAction
    data object OnReportClick : HistoryAction

    /** A debug-build menu item (index into DebugTools.items); handled by the Root composable. */
    data class OnDebugItemClick(val index: Int) : HistoryAction
}

sealed interface HistoryEvent {
    /** Reading [id] was deleted; offer "Undo" until [HistoryAction.OnUndoTimeout]. */
    data class ReadingDeleted(val id: Long) : HistoryEvent
}

/**
 * Reading history, newest first, with delete and undo (user stories 1–2).
 *
 * Deleting removes the row straight away and keeps the removed reading in memory; undo puts the
 * same reading back with the same id (research R11). Nothing is pending in the database, so a
 * killed app never leaves a half-deleted reading.
 *
 * Feature 002: a deleted reading's photo file stays while Undo is offered and is deleted when
 * the Undo window ends (research P9). Each delete keeps its own Undo, so overlapping deletes
 * can't restore or delete the wrong reading.
 */
class HistoryViewModel(
    private val dataSource: ReadingLocalDataSource,
    private val zone: () -> ZoneId,
    private val photoStore: PhotoStore,
) : ViewModel() {

    private val dialogs = MutableStateFlow(HistoryState(isLoading = false))
    private val dateFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

    val state: StateFlow<HistoryState> = combine(dataSource.observeAll(), dialogs) { readings, ui ->
        val current = zone().normalized()
        ui.copy(items = readings.map { it.toHistoryItemUi(current) }, isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryState())

    private val _events = Channel<HistoryEvent>(Channel.BUFFERED)
    val events: Flow<HistoryEvent> = _events.receiveAsFlow()

    /** Deleted readings that can still be undone, by id. */
    private val undoable = mutableMapOf<Long, Reading>()

    fun onAction(action: HistoryAction) {
        when (action) {
            is HistoryAction.OnDeleteClick -> dialogs.update { it.copy(confirmDeleteId = action.id) }
            HistoryAction.OnDeleteDismiss -> dialogs.update { it.copy(confirmDeleteId = null) }
            HistoryAction.OnDeleteConfirm -> {
                val id = dialogs.value.confirmDeleteId ?: return
                dialogs.update { it.copy(confirmDeleteId = null) }
                delete(id)
            }
            is HistoryAction.DeleteReading -> delete(action.id)
            is HistoryAction.OnUndoClick -> undoDelete(action.id)
            is HistoryAction.OnUndoTimeout -> {
                val gone = undoable.remove(action.id) ?: return
                gone.photo?.let { viewModelScope.launch { photoStore.delete(it) } }
            }
            HistoryAction.OnMenuClick -> dialogs.update { it.copy(isMenuOpen = true) }
            HistoryAction.OnMenuDismiss, HistoryAction.OnAboutClick, HistoryAction.OnExportClick, HistoryAction.OnBackupClick, HistoryAction.OnReportClick, is HistoryAction.OnDebugItemClick -> dialogs.update { it.copy(isMenuOpen = false) }
            HistoryAction.OnAddClick, is HistoryAction.OnReadingClick -> Unit
        }
    }

    private fun delete(id: Long) {
        viewModelScope.launch {
            val reading = (dataSource.get(id) as? Result.Success)?.data ?: return@launch
            if (dataSource.delete(reading) is Result.Success) {
                undoable[reading.id] = reading
                _events.send(HistoryEvent.ReadingDeleted(reading.id))
            }
        }
    }

    private fun undoDelete(id: Long) {
        val reading = undoable.remove(id) ?: return
        viewModelScope.launch { dataSource.restore(reading) }
    }

    private fun Reading.toHistoryItemUi(currentZone: ZoneId): HistoryItemUi {
        val dateText = measuredAt.atZone(zoneId).format(dateFormatter)
        val otherZone = zoneId.normalized() != currentZone
        return HistoryItemUi(
            id = id,
            dateText = dateText,
            dateLabel = if (otherZone) {
                UiText.StringResource(R.string.date_with_zone, listOf(dateText, zoneId.id))
            } else {
                UiText.DynamicString(dateText)
            },
            systolic = systolic,
            diastolic = diastolic,
            pulse = pulse,
            category = category,
            recordedInOtherZone = otherZone,
            hasPhoto = photo != null,
        )
    }
}
