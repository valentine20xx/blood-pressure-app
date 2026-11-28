package dev.bplog.app.ui.about

import dev.bplog.app.R
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.fakes.FakeDataWiper
import dev.bplog.app.fakes.MainDispatcherRule
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** "Delete all data" needs two confirmations (FR-010). */
class AboutViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val wiper = FakeDataWiper()
    private val vm = AboutViewModel(wiper)

    @Test
    fun twoConfirmationsThenWipe() = runTest {
        vm.onAction(AboutAction.OnDeleteAllClick)
        assertEquals(DeleteAllStep.FIRST, vm.state.value.deleteAllStep)
        vm.onAction(AboutAction.OnContinueClick)
        assertEquals(DeleteAllStep.FINAL, vm.state.value.deleteAllStep)
        assertEquals(0, wiper.calls)

        vm.onAction(AboutAction.OnConfirmDeleteAllClick)

        assertEquals(AboutEvent.DataDeleted, vm.events.first())
        assertEquals(1, wiper.calls)
        assertEquals(DeleteAllStep.NONE, vm.state.value.deleteAllStep)
        assertFalse(vm.state.value.isDeleting)
    }

    @Test
    fun dismissingCancelsAtEitherStep() {
        vm.onAction(AboutAction.OnDeleteAllClick)
        vm.onAction(AboutAction.OnDialogDismiss)
        assertEquals(DeleteAllStep.NONE, vm.state.value.deleteAllStep)

        vm.onAction(AboutAction.OnDeleteAllClick)
        vm.onAction(AboutAction.OnContinueClick)
        vm.onAction(AboutAction.OnDialogDismiss)
        assertEquals(DeleteAllStep.NONE, vm.state.value.deleteAllStep)
        assertEquals(0, wiper.calls)
    }

    @Test
    fun confirmWithoutTheFirstStepDoesNothing() {
        vm.onAction(AboutAction.OnConfirmDeleteAllClick)
        assertEquals(0, wiper.calls)
    }

    @Test
    fun failureShowsAnError() = runTest {
        wiper.error = DataError.Local.UNKNOWN
        vm.onAction(AboutAction.OnDeleteAllClick)
        vm.onAction(AboutAction.OnContinueClick)
        vm.onAction(AboutAction.OnConfirmDeleteAllClick)

        assertEquals(AboutEvent.ShowError(UiText.StringResource(R.string.error_unknown)), vm.events.first())
    }
}
