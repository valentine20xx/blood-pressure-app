package dev.bplog.app.ui.export

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bplog.app.R
import dev.bplog.app.domain.CsvFormatter
import dev.bplog.app.domain.ExportFileStore
import dev.bplog.app.domain.ReadingLocalDataSource
import dev.bplog.app.domain.model.ExportError
import dev.bplog.app.domain.model.ExportRequest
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

data class ExportState(
    val from: LocalDate,
    val to: LocalDate,
    /** Readings in the range right now (preview before exporting). */
    val readingCount: Int = 0,
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val showFromPicker: Boolean = false,
    val showToPicker: Boolean = false,
) {
    val request: ExportRequest get() = ExportRequest(from, to)
    val rangeError: UiText? get() = if (request.isValid) null else ExportError.INVALID_RANGE.toUiText()
    val fileName: String get() = CsvFormatter.fileName(from, to)
    val fromText: String get() = from.format(DATE_FORMAT)
    val toText: String get() = to.format(DATE_FORMAT)
    val countText: UiText get() = UiText.PluralResource(R.plurals.export_count, readingCount, listOf(readingCount))

    private companion object {
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    }
}

sealed interface ExportAction {
    /** Navigation, handled by the Root composable. */
    data object OnBackClick : ExportAction
    data object OnFromClick : ExportAction
    data object OnToClick : ExportAction
    data class OnFromPicked(val date: LocalDate) : ExportAction
    data class OnToPicked(val date: LocalDate) : ExportAction
    data object OnPickerDismiss : ExportAction
    data object OnSaveClick : ExportAction

    /** The URI the user picked in the system "save as" screen; null if they cancelled. */
    data class OnSaveLocationChosen(val uri: String?) : ExportAction
    data object OnShareClick : ExportAction
}

sealed interface ExportEvent {
    /** Open the system "save as" screen with this suggested file name. */
    data class ChooseSaveLocation(val fileName: String) : ExportEvent

    /** Open the system share sheet for this file URI. */
    data class Share(val uri: String) : ExportEvent
    data class ShowMessage(val message: UiText) : ExportEvent
}

/**
 * Export a date range to CSV (user story 4, spec FR-016/FR-017). Nothing leaves the device
 * until the user picks a save location or a share target in a system screen.
 */
class ExportViewModel(
    private val dataSource: ReadingLocalDataSource,
    private val fileStore: ExportFileStore,
    clock: () -> Instant,
    zone: () -> ZoneId,
) : ViewModel() {

    private val form: MutableStateFlow<ExportState>

    init {
        // Default: the last 30 days, up to today in the device's zone (data-model.md).
        val today = clock().atZone(zone()).toLocalDate()
        form = MutableStateFlow(ExportState(from = today.minusDays(DEFAULT_DAYS), to = today, isLoading = false))
        viewModelScope.launch { fileStore.cleanOld() }
    }

    val state: StateFlow<ExportState> = combine(dataSource.observeAll(), form) { readings, f ->
        val request = f.request
        f.copy(readingCount = if (request.isValid) readings.count(request::contains) else 0, isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), form.value.copy(isLoading = true))

    private val _events = Channel<ExportEvent>(Channel.BUFFERED)
    val events: Flow<ExportEvent> = _events.receiveAsFlow()

    fun onAction(action: ExportAction) {
        when (action) {
            ExportAction.OnFromClick -> form.update { it.copy(showFromPicker = true) }
            ExportAction.OnToClick -> form.update { it.copy(showToPicker = true) }
            ExportAction.OnPickerDismiss -> form.update { it.copy(showFromPicker = false, showToPicker = false) }
            is ExportAction.OnFromPicked -> form.update { it.copy(from = action.date, showFromPicker = false) }
            is ExportAction.OnToPicked -> form.update { it.copy(to = action.date, showToPicker = false) }
            ExportAction.OnSaveClick -> runExport { _ ->
                _events.send(ExportEvent.ChooseSaveLocation(form.value.fileName))
            }
            is ExportAction.OnSaveLocationChosen -> {
                val uri = action.uri ?: return
                runExport { csv ->
                    when (val result = fileStore.save(uri, csv)) {
                        is Result.Success -> _events.send(ExportEvent.ShowMessage(UiText.StringResource(R.string.export_saved)))
                        is Result.Error -> _events.send(ExportEvent.ShowMessage(result.error.toUiText()))
                    }
                }
            }
            ExportAction.OnShareClick -> runExport { csv ->
                when (val result = fileStore.createShareFile(form.value.fileName, csv)) {
                    is Result.Success -> _events.send(ExportEvent.Share(result.data))
                    is Result.Error -> _events.send(ExportEvent.ShowMessage(result.error.toUiText()))
                }
            }
            ExportAction.OnBackClick -> Unit
        }
    }

    /**
     * Checks the range and builds the CSV, then runs [onReady] with it. Shows a message instead
     * when the range is invalid or empty, so no empty file is ever created (spec US4 scenario 3).
     */
    private fun runExport(onReady: suspend (csv: String) -> Unit) {
        if (form.value.isBusy) return
        val request = form.value.request
        viewModelScope.launch {
            if (!request.isValid) {
                _events.send(ExportEvent.ShowMessage(ExportError.INVALID_RANGE.toUiText()))
                return@launch
            }
            form.update { it.copy(isBusy = true) }
            try {
                when (val result = dataSource.readingsForExport(request)) {
                    is Result.Error -> _events.send(ExportEvent.ShowMessage(result.error.toUiText()))
                    is Result.Success ->
                        if (result.data.isEmpty()) {
                            _events.send(ExportEvent.ShowMessage(ExportError.NOTHING_TO_EXPORT.toUiText()))
                        } else {
                            onReady(CsvFormatter.format(result.data))
                        }
                }
            } finally {
                form.update { it.copy(isBusy = false) }
            }
        }
    }

    private companion object {
        const val DEFAULT_DAYS = 30L
    }
}
