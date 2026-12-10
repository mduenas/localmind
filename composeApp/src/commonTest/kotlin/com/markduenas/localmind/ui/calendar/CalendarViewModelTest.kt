package com.markduenas.localmind.ui.calendar

import com.markduenas.localmind.data.repository.FakeNoteRepository
import com.markduenas.localmind.data.repository.FakeTaskRepository
import com.markduenas.localmind.data.repository.testTask
import com.markduenas.localmind.domain.model.CalendarItem
import com.markduenas.localmind.domain.usecase.GetCalendarItemsUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {

    private val taskRepository = FakeTaskRepository()
    private val noteRepository = FakeNoteRepository()

    private val thisMonthStart: LocalDate =
        Clock.System.todayIn(TimeZone.currentSystemDefault()).let { LocalDate(it.year, it.month, 1) }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() =
        CalendarViewModel(GetCalendarItemsUseCase(taskRepository, noteRepository))

    @Test
    fun startsOnCurrentMonthInMonthView() = runTest {
        val viewModel = createViewModel()

        val state = viewModel.uiState.value
        assertEquals(thisMonthStart, state.currentMonthStart)
        assertEquals(CalendarViewMode.MONTH, state.viewMode)
        assertNull(state.selectedDate)
        assertTrue(state.isLoading)
    }

    @Test
    fun loadsItemsForCurrentMonthOnly() = runTest {
        val inMonth = testTask(id = "in", dueDate = thisMonthStart.monthEnd())
        val nextMonth = testTask(id = "next", dueDate = thisMonthStart.nextMonthStart())
        taskRepository.seed(inMonth, nextMonth)

        val viewModel = createViewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(mapOf(thisMonthStart.monthEnd() to listOf(CalendarItem.TaskItem(inMonth))), state.itemsByDate)
    }

    @Test
    fun nextMonthMovesForwardAndReloads() = runTest {
        val nextMonthTask = testTask(id = "next", dueDate = thisMonthStart.nextMonthStart())
        taskRepository.seed(nextMonthTask)
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.selectDate(thisMonthStart)

        viewModel.nextMonth()
        assertTrue(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.selectedDate)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(thisMonthStart.nextMonthStart(), state.currentMonthStart)
        assertFalse(state.isLoading)
        assertEquals(listOf(CalendarItem.TaskItem(nextMonthTask)), state.itemsByDate[thisMonthStart.nextMonthStart()])
    }

    @Test
    fun prevMonthMovesBackAndClearsSelection() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.selectDate(thisMonthStart)

        viewModel.prevMonth()
        advanceUntilIdle()

        assertEquals(thisMonthStart.prevMonthStart(), viewModel.uiState.value.currentMonthStart)
        assertNull(viewModel.uiState.value.selectedDate)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun nextThenPrevReturnsToStartMonth() = runTest {
        val viewModel = createViewModel()

        viewModel.nextMonth()
        viewModel.prevMonth()
        advanceUntilIdle()

        assertEquals(thisMonthStart, viewModel.uiState.value.currentMonthStart)
    }

    @Test
    fun selectingSameDateTwiceClearsSelection() = runTest {
        val viewModel = createViewModel()
        val date = thisMonthStart.monthEnd()

        viewModel.selectDate(date)
        assertEquals(date, viewModel.uiState.value.selectedDate)

        viewModel.selectDate(date)
        assertNull(viewModel.uiState.value.selectedDate)
    }

    @Test
    fun selectingAnotherDateReplacesSelection() = runTest {
        val viewModel = createViewModel()

        viewModel.selectDate(thisMonthStart)
        viewModel.selectDate(thisMonthStart.monthEnd())

        assertEquals(thisMonthStart.monthEnd(), viewModel.uiState.value.selectedDate)
    }

    @Test
    fun toggleViewModeSwitchesBetweenMonthAndWeek() = runTest {
        val viewModel = createViewModel()

        viewModel.toggleViewMode()
        assertEquals(CalendarViewMode.WEEK, viewModel.uiState.value.viewMode)

        viewModel.toggleViewMode()
        assertEquals(CalendarViewMode.MONTH, viewModel.uiState.value.viewMode)
    }

    @Test
    fun loadFailureShowsErrorAndClearErrorRemovesIt() = runTest {
        taskRepository.readError = IllegalStateException("db closed")

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals("db closed", viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)

        viewModel.clearError()
        assertNull(viewModel.uiState.value.error)
    }
}
