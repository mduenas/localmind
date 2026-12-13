package com.markduenas.localmind.ui.notes

import com.markduenas.localmind.data.repository.FakeNoteRepository
import com.markduenas.localmind.data.repository.testNote
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class NoteListViewModelTest {

    private val repository = FakeNoteRepository()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startsLoadingThenShowsNotes() = runTest {
        val note = testNote()
        repository.seed(note)

        val viewModel = NoteListViewModel(repository)
        assertTrue(viewModel.uiState.value.isLoading)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(listOf(note), viewModel.uiState.value.notes)
    }

    @Test
    fun emptyStoreShowsNoNotes() = runTest {
        val viewModel = NoteListViewModel(repository)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.notes.isEmpty())
    }

    @Test
    fun loadFailureShowsError() = runTest {
        repository.readError = IllegalStateException("db closed")

        val viewModel = NoteListViewModel(repository)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals("db closed", viewModel.uiState.value.error)
    }

    @Test
    fun deleteRemovesNoteAndUndoBringsItBack() = runTest {
        val note = testNote(id = "n1")
        repository.seed(note, testNote(id = "n2"))
        val viewModel = NoteListViewModel(repository)
        advanceUntilIdle()

        viewModel.deleteNote("n1")
        advanceUntilIdle()
        assertEquals(listOf("n1"), repository.deletedNoteIds)
        assertEquals(listOf("n2"), viewModel.uiState.value.notes.map { it.id })

        viewModel.undoDelete(note)
        advanceUntilIdle()
        assertEquals(listOf(note), repository.createdNotes)
        assertEquals(setOf("n1", "n2"), viewModel.uiState.value.notes.map { it.id }.toSet())
    }

    @Test
    fun deleteFailureShowsErrorAndClearErrorRemovesIt() = runTest {
        repository.seed(testNote(id = "n1"))
        val viewModel = NoteListViewModel(repository)
        advanceUntilIdle()
        repository.writeError = IllegalStateException("locked")

        viewModel.deleteNote("n1")
        advanceUntilIdle()
        assertEquals("locked", viewModel.uiState.value.error)
        assertEquals(1, viewModel.uiState.value.notes.size)

        viewModel.clearError()
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun undoFailureShowsError() = runTest {
        val viewModel = NoteListViewModel(repository)
        advanceUntilIdle()
        repository.writeError = IllegalStateException("disk full")

        viewModel.undoDelete(testNote())
        advanceUntilIdle()

        assertEquals("disk full", viewModel.uiState.value.error)
    }
}
