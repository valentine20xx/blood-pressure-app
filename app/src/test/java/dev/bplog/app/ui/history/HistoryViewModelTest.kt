package dev.bplog.app.ui.history

import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.fakes.FakePhotoStore
import dev.bplog.app.fakes.FakeReadingLocalDataSource
import dev.bplog.app.fakes.FixedClock
import dev.bplog.app.fakes.MainDispatcherRule
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** History list, delete and undo (user story 2, research R11). */
class HistoryViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val clock = FixedClock()
    private val dataSource = FakeReadingLocalDataSource()

    private fun reading(minutesAgo: Long, systolic: Int = 120, zone: String = "Europe/Berlin", note: String? = null): Reading {
        val at = clock.now.minusSeconds(minutesAgo * 60)
        return Reading(
            systolic = systolic, diastolic = 80, pulse = null, measuredAt = at, zoneId = ZoneId.of(zone),
            arm = null, position = null, note = note, createdAt = at, updatedAt = at,
        )
    }

    private val photoStore = FakePhotoStore()

    private fun viewModel() = HistoryViewModel(dataSource, clock.zoneProvider, photoStore)

    /** Subscribes so the WhileSubscribed state starts, then returns the current value. */
    private suspend fun HistoryViewModel.current(): HistoryState = state.first { !it.isLoading }

    @Test
    fun emptyDataSourceShowsEmptyState() = runTest {
        assertTrue(viewModel().current().isEmpty)
    }

    @Test
    fun itemsAreNewestFirstWithCategoryAndZoneLabel() = runTest {
        dataSource.seed(reading(minutesAgo = 60, systolic = 125))
        dataSource.seed(reading(minutesAgo = 5, systolic = 145, zone = "Asia/Tokyo"))

        val items = viewModel().current().items
        assertEquals(listOf(145, 125), items.map { it.systolic })
        assertEquals(BpCategory.IsolatedSystolic(1), items[0].category)
        assertEquals(BpCategory.Normal, items[1].category)
        assertTrue(items[0].recordedInOtherZone)
        assertIs<UiText.StringResource>(items[0].dateLabel)
        assertFalse(items[1].recordedInOtherZone)
        assertEquals(UiText.DynamicString(items[1].dateText), items[1].dateLabel)
    }

    @Test
    fun deleteAsksForConfirmationFirst() = runTest {
        val r = dataSource.seed(reading(minutesAgo = 10))
        val vm = viewModel()
        vm.current()

        vm.onAction(HistoryAction.OnDeleteClick(r.id))
        assertEquals(r.id, vm.current().confirmDeleteId)
        assertEquals(1, dataSource.all.size)

        vm.onAction(HistoryAction.OnDeleteDismiss)
        assertNull(vm.current().confirmDeleteId)
        assertEquals(1, dataSource.all.size)
    }

    @Test
    fun confirmedDeleteRemovesTheReadingAndOffersUndo() = runTest {
        val r = dataSource.seed(reading(minutesAgo = 10))
        val vm = viewModel()

        vm.onAction(HistoryAction.OnDeleteClick(r.id))
        vm.onAction(HistoryAction.OnDeleteConfirm)

        assertEquals(HistoryEvent.ReadingDeleted(r.id), vm.events.first())
        assertTrue(dataSource.all.isEmpty())
        assertTrue(vm.current().isEmpty)
        assertNull(vm.current().confirmDeleteId)
    }

    @Test
    fun undoRestoresAnIdenticalReadingWithTheSameId() = runTest {
        val original = dataSource.seed(reading(minutesAgo = 10, note = "keep me"))
        val vm = viewModel()

        vm.onAction(HistoryAction.DeleteReading(original.id))
        vm.events.first()
        vm.onAction(HistoryAction.OnUndoClick(original.id))

        assertEquals(listOf(original), dataSource.all)
    }

    @Test
    fun undoAfterTheWindowClosedDoesNothing() = runTest {
        val r = dataSource.seed(reading(minutesAgo = 10))
        val vm = viewModel()

        vm.onAction(HistoryAction.DeleteReading(r.id))
        vm.events.first()
        vm.onAction(HistoryAction.OnUndoTimeout(r.id))
        vm.onAction(HistoryAction.OnUndoClick(r.id))

        assertTrue(dataSource.all.isEmpty())
    }

    @Test
    fun undoOnlyRestoresOnce() = runTest {
        val r = dataSource.seed(reading(minutesAgo = 10))
        val vm = viewModel()

        vm.onAction(HistoryAction.DeleteReading(r.id))
        vm.events.first()
        vm.onAction(HistoryAction.OnUndoClick(r.id))
        vm.onAction(HistoryAction.OnUndoClick(r.id)) // would throw in the fake if it restored the same id twice

        assertEquals(1, dataSource.all.size)
    }

    @Test
    fun deletingAMissingReadingIsIgnored() = runTest {
        val vm = viewModel()
        vm.onAction(HistoryAction.DeleteReading(42))
        assertTrue(dataSource.all.isEmpty())
    }

    @Test
    fun menuOpensAndClosesWhenAboutIsChosen() = runTest {
        val vm = viewModel()
        vm.onAction(HistoryAction.OnMenuClick)
        assertTrue(vm.current().isMenuOpen)
        vm.onAction(HistoryAction.OnAboutClick)
        assertFalse(vm.current().isMenuOpen)
    }

    // Feature 002 (contracts/ui-navigation.md "History").

    @Test
    fun photoOnlyAndPartialReadingsHaveNoCategoryAndShowThePhoto() = runTest {
        val photo = PhotoRef("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg")
        dataSource.seed(reading(minutesAgo = 30).copy(systolic = null, diastolic = null, photo = photo))
        dataSource.seed(reading(minutesAgo = 20).copy(systolic = 128, diastolic = null, photo = photo))
        dataSource.seed(reading(minutesAgo = 10, systolic = 128))

        val (complete, systolicOnly, photoOnly) = viewModel().current().items

        assertEquals(BpCategory.Normal, complete.category)
        assertFalse(complete.hasPhoto)
        assertTrue(complete.hasValues)

        assertEquals(128, systolicOnly.systolic)
        assertNull(systolicOnly.diastolic)
        assertNull(systolicOnly.category)
        assertFalse(systolicOnly.hasValues)
        assertTrue(systolicOnly.hasPhoto)

        assertNull(photoOnly.systolic)
        assertNull(photoOnly.category)
        assertFalse(photoOnly.hasValues)
        assertTrue(photoOnly.hasPhoto)
    }

    // Feature 002 US3: the photo file of a deleted reading (FR-019, research P9).

    @Test
    fun deletingAPhotoReadingKeepsTheFileWhileUndoIsOffered() = runTest {
        val photo = photoStore.newRef()
        val r = dataSource.seed(reading(minutesAgo = 10).copy(photo = photo))
        val vm = viewModel()

        vm.onAction(HistoryAction.DeleteReading(r.id))
        vm.events.first()

        assertTrue(photoStore.deleted.isEmpty())
        vm.onAction(HistoryAction.OnUndoClick(r.id))
        assertEquals(photo, dataSource.all.single().photo)
        vm.onAction(HistoryAction.OnUndoTimeout(r.id)) // undone already: nothing to delete
        assertTrue(photoStore.deleted.isEmpty())
    }

    @Test
    fun theFileIsDeletedOnceWhenTheUndoWindowEnds() = runTest {
        val photo = photoStore.newRef()
        val r = dataSource.seed(reading(minutesAgo = 10).copy(photo = photo))
        val vm = viewModel()

        vm.onAction(HistoryAction.DeleteReading(r.id))
        vm.events.first()
        vm.onAction(HistoryAction.OnUndoTimeout(r.id))
        vm.onAction(HistoryAction.OnUndoTimeout(r.id))

        assertEquals(listOf(photo), photoStore.deleted)
        vm.onAction(HistoryAction.OnUndoClick(r.id))
        assertTrue(dataSource.all.isEmpty())
    }

    @Test
    fun overlappingDeletesEachKeepTheirOwnUndo() = runTest {
        val firstPhoto = photoStore.newRef()
        val first = dataSource.seed(reading(minutesAgo = 20).copy(photo = firstPhoto))
        val second = dataSource.seed(reading(minutesAgo = 10, systolic = 131))
        val vm = viewModel()

        vm.onAction(HistoryAction.DeleteReading(first.id))
        vm.events.first()
        vm.onAction(HistoryAction.DeleteReading(second.id))
        vm.events.first()

        vm.onAction(HistoryAction.OnUndoTimeout(first.id))
        vm.onAction(HistoryAction.OnUndoClick(second.id))

        assertEquals(listOf(firstPhoto), photoStore.deleted)
        assertEquals(listOf(second), dataSource.all)
    }
}
