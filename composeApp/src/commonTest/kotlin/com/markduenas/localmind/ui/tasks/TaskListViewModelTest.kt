package com.markduenas.localmind.ui.tasks

import com.markduenas.localmind.data.repository.FakeTaskRepository
import com.markduenas.localmind.data.repository.testTask
import com.markduenas.localmind.domain.model.TaskStatus
import com.markduenas.localmind.domain.usecase.CompleteTaskUseCase
import com.markduenas.localmind.domain.usecase.GetTodayTasksUseCase
import com.markduenas.localmind.domain.usecase.GetUpcomingTasksUseCase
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
class TaskListViewModelTest {

    private val repository = FakeTaskRepository()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = TaskListViewModel(
        getTodayTasksUseCase = GetTodayTasksUseCase(repository),
        getUpcomingTasksUseCase = GetUpcomingTasksUseCase(repository),
        taskRepository = repository,
        completeTaskUseCase = CompleteTaskUseCase(repository),
    )

    @Test
    fun startsLoadingThenShowsTasks() = runTest {
        val task = testTask()
        repository.seed(task)

        val viewModel = createViewModel()
        assertTrue(viewModel.uiState.value.isLoading)

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(listOf(task), state.todayTasks)
        assertEquals(listOf(task), state.upcomingTasks)
        assertEquals(listOf(task), state.allTasks)
        assertNull(state.error)
    }

    @Test
    fun upcomingSectionUsesSevenDayWindow() = runTest {
        createViewModel()
        advanceUntilIdle()

        assertEquals(listOf(7), repository.upcomingDaysRequested)
    }

    @Test
    fun loadFailureShowsErrorAndStopsLoading() = runTest {
        repository.readError = IllegalStateException("db closed")

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals("db closed", viewModel.uiState.value.error)
    }

    @Test
    fun togglingPendingTaskCompletesIt() = runTest {
        repository.seed(testTask(id = "t1", status = TaskStatus.PENDING))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.toggleComplete("t1")
        advanceUntilIdle()

        assertEquals(listOf("t1" to TaskStatus.COMPLETED), repository.statusUpdates)
    }

    @Test
    fun togglingCompletedTaskReopensIt() = runTest {
        repository.seed(testTask(id = "t1", status = TaskStatus.COMPLETED))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.toggleComplete("t1")
        advanceUntilIdle()

        assertEquals(listOf("t1" to TaskStatus.PENDING), repository.statusUpdates)
    }

    @Test
    fun togglingUnknownTaskDoesNothing() = runTest {
        repository.seed(testTask(id = "t1"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.toggleComplete("missing")
        advanceUntilIdle()

        assertTrue(repository.statusUpdates.isEmpty())
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun toggleFailureShowsError() = runTest {
        repository.seed(testTask(id = "t1"))
        val viewModel = createViewModel()
        advanceUntilIdle()
        repository.writeError = IllegalStateException("write failed")

        viewModel.toggleComplete("t1")
        advanceUntilIdle()

        assertEquals("write failed", viewModel.uiState.value.error)
    }

    @Test
    fun deleteRemovesTaskFromLists() = runTest {
        repository.seed(testTask(id = "t1"), testTask(id = "t2"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.deleteTask("t1")
        advanceUntilIdle()

        assertEquals(listOf("t1"), repository.deletedTaskIds)
        assertEquals(listOf("t2"), viewModel.uiState.value.allTasks.map { it.id })
        assertEquals(listOf("t2"), viewModel.uiState.value.todayTasks.map { it.id })
    }

    @Test
    fun undoDeleteRestoresSameTask() = runTest {
        val task = testTask(id = "t1")
        repository.seed(task)
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.deleteTask("t1")
        advanceUntilIdle()
        viewModel.undoDelete(task)
        advanceUntilIdle()

        assertEquals(listOf(task), repository.createdTasks)
        assertEquals(listOf(task), viewModel.uiState.value.allTasks)
    }

    @Test
    fun deleteFailureShowsErrorAndClearErrorRemovesIt() = runTest {
        repository.seed(testTask(id = "t1"))
        val viewModel = createViewModel()
        advanceUntilIdle()
        repository.writeError = IllegalStateException("locked")

        viewModel.deleteTask("t1")
        advanceUntilIdle()
        assertEquals("locked", viewModel.uiState.value.error)
        assertEquals(1, viewModel.uiState.value.allTasks.size)

        viewModel.clearError()
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun undoDeleteFailureShowsError() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        repository.writeError = IllegalStateException("disk full")

        viewModel.undoDelete(testTask())
        advanceUntilIdle()

        assertEquals("disk full", viewModel.uiState.value.error)
    }
}
