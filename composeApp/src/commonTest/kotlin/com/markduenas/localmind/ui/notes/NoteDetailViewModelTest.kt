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
class NoteDetailViewModelTest {

    private val repository = FakeNoteRepository()
    private lateinit var viewModel: NoteDetailViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        viewModel = NoteDetailViewModel(repository)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialStateIsLoadingWithNoNote() {
        assertTrue(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.note)
    }

    @Test
    fun loadsExistingNote() = runTest {
        val note = testNote(id = "n1")
        repository.seed(note)

        viewModel.loadNote("n1")
        advanceUntilIdle()

        assertEquals(note, viewModel.uiState.value.note)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun missingNoteStopsLoadingWithNoNote() = runTest {
        viewModel.loadNote("missing")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.note)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun loadFailureShowsError() = runTest {
        repository.readError = IllegalStateException("db closed")

        viewModel.loadNote("n1")
        advanceUntilIdle()

        assertEquals("db closed", viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun deleteMarksNoteDeleted() = runTest {
        repository.seed(testNote(id = "n1"))
        viewModel.loadNote("n1")
        advanceUntilIdle()

        viewModel.deleteNote()
        advanceUntilIdle()

        assertEquals(listOf("n1"), repository.deletedNoteIds)
        assertTrue(viewModel.uiState.value.isDeleted)
    }

    @Test
    fun deleteBeforeLoadDoesNothing() = runTest {
        viewModel.deleteNote()
        advanceUntilIdle()

        assertTrue(repository.deletedNoteIds.isEmpty())
        assertFalse(viewModel.uiState.value.isDeleted)
    }

    @Test
    fun deleteFailureShowsErrorAndClearErrorRemovesIt() = runTest {
        repository.seed(testNote(id = "n1"))
        viewModel.loadNote("n1")
        advanceUntilIdle()
        repository.writeError = IllegalStateException("locked")

        viewModel.deleteNote()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isDeleted)
        assertEquals("locked", viewModel.uiState.value.error)

        viewModel.clearError()
        assertNull(viewModel.uiState.value.error)
    }
}
