package com.adll.de_general.feature.journal.ui

import com.adll.de_general.feature.journal.data.FakeJournalDao
import com.adll.de_general.feature.journal.data.JournalRepository
import com.adll.de_general.feature.journal.domain.DateAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The delete dialog. There is no trash and no backup, so the only thing between a mis-tap and a
 * lost entry is that [JournalViewModel.requestDelete] asks rather than deletes.
 */
class JournalViewModelTest {

    /** Thursday 22 October 2026, 08:45 PM in New York. */
    private val now = 1_792_716_300_000L

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        // viewModelScope runs on Dispatchers.Main.immediate, which has no implementation off
        // Android until a test dispatcher is installed here.
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun fixture(): Pair<JournalViewModel, FakeJournalDao> {
        val dao = FakeJournalDao()
        val repository = JournalRepository(dao) { now }
        repository.write("walked home")
        val viewModel = JournalViewModel(repository, { now }, { TimeZone.of("America/New_York") })
        return viewModel to dao
    }

    @Test
    fun askingToDeleteOnlyAsks() = runTest(dispatcher) {
        val (viewModel, dao) = fixture()
        advanceUntilIdle()
        val entry = viewModel.uiState.value.entries.single()

        viewModel.requestDelete(entry)
        advanceUntilIdle()

        assertEquals(entry, viewModel.uiState.value.pendingDelete)
        assertEquals(1, dao.rows.value.size)
    }

    @Test
    fun keepingItLeavesTheEntryAlone() = runTest(dispatcher) {
        val (viewModel, dao) = fixture()
        advanceUntilIdle()

        viewModel.requestDelete(viewModel.uiState.value.entries.single())
        viewModel.cancelDelete()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.pendingDelete)
        assertEquals(1, dao.rows.value.size)
    }

    @Test
    fun confirmingDeletesTheEntryThatWasAskedAbout() = runTest(dispatcher) {
        val (viewModel, dao) = fixture()
        advanceUntilIdle()

        viewModel.requestDelete(viewModel.uiState.value.entries.single())
        viewModel.confirmDelete()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.pendingDelete)
        assertEquals(emptyList(), dao.rows.value)
        assertEquals(emptyList(), viewModel.uiState.value.entries)
    }

    /** A stray confirm — a double tap after the dialog closed — must not delete anything. */
    @Test
    fun confirmingWithNothingPendingDoesNothing() = runTest(dispatcher) {
        val (viewModel, dao) = fixture()
        advanceUntilIdle()

        viewModel.confirmDelete()
        advanceUntilIdle()

        assertEquals(1, dao.rows.value.size)
    }

    /** "Show all" clears the search and the day together, or it could leave the list empty. */
    @Test
    fun showAllClearsTheSearchAndTheDay() = runTest(dispatcher) {
        val (viewModel, _) = fixture()
        advanceUntilIdle()
        viewModel.onFilterChange(DateAnchor.Yesterday)
        viewModel.onQueryChange("nothing like this")
        assertTrue(viewModel.uiState.value.visibleEntries.isEmpty())

        viewModel.showAll()

        assertNull(viewModel.uiState.value.filter)
        assertEquals("", viewModel.uiState.value.query)
        assertEquals(1, viewModel.uiState.value.visibleEntries.size)
    }
}
