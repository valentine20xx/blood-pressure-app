package dev.bplog.app.ui.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bplog.app.R
import dev.bplog.app.domain.ReadingLocalDataSource
import dev.bplog.app.domain.model.ExportRequest
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.report.ReportBuilder
import dev.bplog.app.domain.report.ReportContent
import dev.bplog.app.domain.report.ReportError
import dev.bplog.app.domain.report.ReportExporter
import dev.bplog.app.domain.report.ReportLabels
import dev.bplog.app.domain.report.ReportLayout
import dev.bplog.app.domain.report.ReportRequest
import dev.bplog.app.domain.util.Result
import dev.bplog.app.ui.util.UiText
import dev.bplog.app.ui.util.toUiText
import kotlinx.coroutines.Job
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
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Pages drawn so far of the total (contracts/ui-navigation.md item 6). */
data class ReportProgress(val page: Int, val of: Int)

data class ReportState(
    val from: LocalDate,
    val to: LocalDate,
    /** Readings in the range right now. */
    val readingCount: Int = 0,
    val isLoading: Boolean = true,
    /** Non-null while a report is being written. */
    val progress: ReportProgress? = null,
    val showFromPicker: Boolean = false,
    val showToPicker: Boolean = false,
) {
    val request: ExportRequest get() = ExportRequest(from, to)
    val rangeError: UiText? get() = if (request.isValid) null else ReportError.INVALID_RANGE.toUiText()
    val fileName: String get() = ReportLayout.fileName(request)
    val isWorking: Boolean get() = progress != null
    val canCreate: Boolean get() = !isLoading && !isWorking && request.isValid && readingCount > 0
    val fromText: String get() = from.format(DATE_FORMAT)
    val toText: String get() = to.format(DATE_FORMAT)
    val countText: UiText get() = UiText.PluralResource(R.plurals.report_count, readingCount, listOf(readingCount))

    private companion object {
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    }
}

sealed interface ReportAction {
    /** Navigation, handled by the Root composable. */
    data object OnBackClick : ReportAction
    data object OnFromClick : ReportAction
    data object OnToClick : ReportAction
    data class OnFromPicked(val date: LocalDate) : ReportAction
    data class OnToPicked(val date: LocalDate) : ReportAction
    data object OnPickerDismiss : ReportAction
    data object OnSaveClick : ReportAction

    /** The URI the user picked in the system "save as" screen; null if they cancelled. */
    data class OnSaveLocationChosen(val uri: String?) : ReportAction
    data object OnShareClick : ReportAction
    data object OnCancelClick : ReportAction
}

sealed interface ReportEvent {
    /** Open the system "save as" screen with this suggested file name. */
    data class ChooseSaveLocation(val fileName: String) : ReportEvent

    /** Open the system share sheet for this file URI. */
    data class Share(val uri: String) : ReportEvent
    data class ShowMessage(val message: UiText) : ReportEvent
}

/**
 * The PDF report screen (specs/004-pdf-report user story 1; data-model.md "Report screen
 * state"). Nothing leaves the device until the user picks a save location or share target.
 * Leaving the screen cancels a report in progress, and the exporter deletes the partial file.
 */
class ReportViewModel(
    private val dataSource: ReadingLocalDataSource,
    private val exporter: ReportExporter,
    private val labels: () -> ReportLabels,
    private val clock: () -> Instant,
    private val zone: () -> ZoneId,
    private val locale: () -> Locale = { Locale.getDefault() },
) : ViewModel() {

    private val today: LocalDate = clock().atZone(zone()).toLocalDate()
    private val _state = MutableStateFlow(ReportState(from = today, to = today))
    val state: StateFlow<ReportState> = _state.asStateFlow()

    private val _events = Channel<ReportEvent>(Channel.BUFFERED)
    val events: Flow<ReportEvent> = _events.receiveAsFlow()

    private var readings: List<Reading> = emptyList()
    private var job: Job? = null

    init {
        viewModelScope.launch { exporter.cleanOld() }
        viewModelScope.launch {
            dataSource.observeAll().collect { all ->
                readings = all
                _state.update { s ->
                    // The first time, preset the range to all readings (research D5); after
                    // that the user's dates stay as they are.
                    val preset = if (s.isLoading) s.copy(from = oldestDate(all) ?: today, to = today) else s
                    preset.copy(isLoading = false).withCount()
                }
            }
        }
    }

    fun onAction(action: ReportAction) {
        when (action) {
            ReportAction.OnFromClick -> _state.update { it.copy(showFromPicker = true) }
            ReportAction.OnToClick -> _state.update { it.copy(showToPicker = true) }
            ReportAction.OnPickerDismiss -> _state.update { it.copy(showFromPicker = false, showToPicker = false) }
            is ReportAction.OnFromPicked -> _state.update { it.copy(from = action.date, showFromPicker = false).withCount() }
            is ReportAction.OnToPicked -> _state.update { it.copy(to = action.date, showToPicker = false).withCount() }
            ReportAction.OnSaveClick -> {
                if (_state.value.isWorking) return
                val content = buildOrShowError() ?: return
                if (content.rows.isNotEmpty()) send(ReportEvent.ChooseSaveLocation(_state.value.fileName))
            }
            is ReportAction.OnSaveLocationChosen -> {
                val uri = action.uri ?: return
                write { content ->
                    when (val result = exporter.save(uri, content, ::onProgress)) {
                        is Result.Success -> _events.send(ReportEvent.ShowMessage(UiText.StringResource(R.string.report_saved)))
                        is Result.Error -> _events.send(ReportEvent.ShowMessage(result.error.toUiText()))
                    }
                }
            }
            ReportAction.OnShareClick -> write { content ->
                when (val result = exporter.createShareFile(_state.value.fileName, content, ::onProgress)) {
                    is Result.Success -> _events.send(ReportEvent.Share(result.data))
                    is Result.Error -> _events.send(ReportEvent.ShowMessage(result.error.toUiText()))
                }
            }
            ReportAction.OnCancelClick -> {
                job?.cancel()
                job = null
                _state.update { it.copy(progress = null) }
            }
            ReportAction.OnBackClick -> Unit
        }
    }

    /** Builds the report content and runs [block] with it, showing progress until it ends. */
    private fun write(block: suspend (ReportContent) -> Unit) {
        if (_state.value.isWorking) return
        val content = buildOrShowError() ?: return
        _state.update { it.copy(progress = ReportProgress(0, 0)) }
        job = viewModelScope.launch {
            try {
                block(content)
            } finally {
                _state.update { it.copy(progress = null) }
            }
        }
    }

    private fun buildOrShowError(): ReportContent? {
        val request = ReportRequest(_state.value.request, clock(), zone(), locale())
        return when (val result = ReportBuilder.build(readings, request, labels())) {
            is Result.Success -> result.data
            is Result.Error -> {
                send(ReportEvent.ShowMessage(result.error.toUiText()))
                null
            }
        }
    }

    private fun onProgress(page: Int, of: Int) {
        _state.update { if (it.isWorking) it.copy(progress = ReportProgress(page, of)) else it }
    }

    private fun send(event: ReportEvent) {
        viewModelScope.launch { _events.send(event) }
    }

    private fun ReportState.withCount(): ReportState =
        copy(readingCount = if (request.isValid) readings.count(request::contains) else 0)

    /** The oldest reading's date in its own zone. */
    private fun oldestDate(all: List<Reading>): LocalDate? =
        all.minOfOrNull { it.measuredAt.atZone(it.zoneId).toLocalDate() }
}
