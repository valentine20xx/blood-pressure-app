package dev.bplog.app.ui.about

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bplog.app.domain.DataWiper
import dev.bplog.app.domain.util.Result
import dev.bplog.app.ui.util.UiText
import dev.bplog.app.ui.util.toUiText
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which "Delete all data" confirmation is showing (FR-010 asks for two). */
enum class DeleteAllStep { NONE, FIRST, FINAL }

data class AboutState(
    val deleteAllStep: DeleteAllStep = DeleteAllStep.NONE,
    val isDeleting: Boolean = false,
)

sealed interface AboutAction {
    /** Navigation, handled by the Root composable. */
    data object OnBackClick : AboutAction
    data object OnDeleteAllClick : AboutAction
    data object OnContinueClick : AboutAction
    data object OnConfirmDeleteAllClick : AboutAction
    data object OnDialogDismiss : AboutAction
}

sealed interface AboutEvent {
    data object DataDeleted : AboutEvent
    data class ShowError(val message: UiText) : AboutEvent
}

class AboutViewModel(private val dataWiper: DataWiper) : ViewModel() {

    private val _state = MutableStateFlow(AboutState())
    val state: StateFlow<AboutState> = _state.asStateFlow()

    private val _events = Channel<AboutEvent>(Channel.BUFFERED)
    val events: Flow<AboutEvent> = _events.receiveAsFlow()

    fun onAction(action: AboutAction) {
        when (action) {
            AboutAction.OnDeleteAllClick -> _state.update { it.copy(deleteAllStep = DeleteAllStep.FIRST) }
            AboutAction.OnContinueClick -> _state.update { it.copy(deleteAllStep = DeleteAllStep.FINAL) }
            AboutAction.OnDialogDismiss -> _state.update { it.copy(deleteAllStep = DeleteAllStep.NONE) }
            AboutAction.OnConfirmDeleteAllClick -> deleteAll()
            AboutAction.OnBackClick -> Unit
        }
    }

    private fun deleteAll() {
        if (_state.value.isDeleting || _state.value.deleteAllStep != DeleteAllStep.FINAL) return
        _state.update { it.copy(deleteAllStep = DeleteAllStep.NONE, isDeleting = true) }
        viewModelScope.launch {
            val result = dataWiper.wipeAll()
            _state.update { it.copy(isDeleting = false) }
            when (result) {
                is Result.Success -> _events.send(AboutEvent.DataDeleted)
                is Result.Error -> _events.send(AboutEvent.ShowError(result.error.toUiText()))
            }
        }
    }
}
