package com.markduenas.localmind.ui.tasks

import com.markduenas.localmind.data.repository.FakeTaskRepository
import com.markduenas.localmind.data.repository.testTask
import com.markduenas.localmind.domain.model.TaskStatus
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
class TaskDetailViewModelTest {

    private val repository = FakeTaskRepository()
    private lateinit var viewModel: TaskDetailViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        viewModel = TaskDetailViewModel(repository)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadsExistingTask() = runTest {
        val task = testTask(id = "t1")
        repository.seed(task)

        viewModel.loadTask("t1")
        advanceUntilIdle()

        assertEquals(task, viewModel.uiState.value.task)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun missingTaskStopsLoadingWithNoTask() = runTest {
        viewModel.loadTask("missing")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.task)
        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun loadFailureShowsError() = runTest {
        repository.readError = IllegalStateException("db closed")

        viewModel.loadTask("t1")
        advanceUntilIdle()

        assertEquals("db closed", viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun toggleCompletesPendingTask() = runTest {
        repository.seed(testTask(id = "t1", status = TaskStatus.PENDING))
        viewModel.loadTask("t1")
        advanceUntilIdle()

        viewModel.toggleComplete()
        advanceUntilIdle()

        assertEquals(listOf("t1" to TaskStatus.COMPLETED), repository.statusUpdates)
    }

    @Test
    fun toggleReopensCompletedTask() = runTest {
        repository.seed(testTask(id = "t1", status = TaskStatus.COMPLETED))
        viewModel.loadTask("t1")
        advanceUntilIdle()

        viewModel.toggleComplete()
        advanceUntilIdle()

        assertEquals(listOf("t1" to TaskStatus.PENDING), repository.statusUpdates)
    }

    @Test
    fun toggleBeforeLoadDoesNothing() = runTest {
        viewModel.toggleComplete()
        advanceUntilIdle()

        assertTrue(repository.statusUpdates.isEmpty())
    }

    @Test
    fun deleteMarksTaskDeleted() = runTest {
        repository.seed(testTask(id = "t1"))
        viewModel.loadTask("t1")
        advanceUntilIdle()

        viewModel.deleteTask()
        advanceUntilIdle()

        assertEquals(listOf("t1"), repository.deletedTaskIds)
        assertTrue(viewModel.uiState.value.isDeleted)
    }

    @Test
    fun deleteBeforeLoadDoesNothing() = runTest {
        viewModel.deleteTask()
        advanceUntilIdle()

        assertTrue(repository.deletedTaskIds.isEmpty())
        assertFalse(viewModel.uiState.value.isDeleted)
    }

    @Test
    fun deleteFailureKeepsTaskAndShowsError() = runTest {
        repository.seed(testTask(id = "t1"))
        viewModel.loadTask("t1")
        advanceUntilIdle()
        repository.writeError = IllegalStateException("locked")

        viewModel.deleteTask()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isDeleted)
        assertEquals("locked", viewModel.uiState.value.error)

        viewModel.clearError()
        assertNull(viewModel.uiState.value.error)
    }
}
