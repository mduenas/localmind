package com.markduenas.localmind.domain.usecase

import com.markduenas.localmind.data.repository.FakeTaskRepository
import com.markduenas.localmind.data.repository.testTask
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class GetUpcomingTasksUseCaseTest {

    private val repository = FakeTaskRepository()
    private val useCase = GetUpcomingTasksUseCase(repository)

    @Test
    fun defaultsToSevenDayWindow() = runBlocking {
        useCase()

        assertEquals(listOf(7), repository.upcomingDaysRequested)
    }

    @Test
    fun passesCustomWindowThrough() = runBlocking {
        useCase(days = 30)

        assertEquals(listOf(30), repository.upcomingDaysRequested)
    }

    @Test
    fun emitsRepositoryTasks() = runBlocking {
        val task = testTask()
        repository.seed(task)

        assertEquals(listOf(task), useCase().first())
    }
}
