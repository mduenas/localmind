package com.markduenas.localmind.data.repository

import com.markduenas.localmind.domain.model.Task
import com.markduenas.localmind.domain.model.TaskStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.LocalDate

class FakeTaskRepository : TaskRepository {

    val createdTasks = mutableListOf<Task>()
    val statusUpdates = mutableListOf<Pair<String, TaskStatus>>()
    val deletedTaskIds = mutableListOf<String>()
    val upcomingDaysRequested = mutableListOf<Int>()

    /** When set, every write (create/update/status/delete) throws this. */
    var writeError: Exception? = null

    /** When set, every read flow fails with this. */
    var readError: Exception? = null

    private val _tasks = MutableStateFlow<List<Task>>(emptyList())

    /** Puts tasks into the store without recording them as created. */
    fun seed(vararg tasks: Task) {
        _tasks.value = _tasks.value + tasks
    }

    private fun <T> readOr(source: Flow<T>): Flow<T> =
        readError?.let { error -> flow { throw error } } ?: source

    private fun failIfWriteError() {
        writeError?.let { throw it }
    }

    override fun getTodayTasks(): Flow<List<Task>> = readOr(_tasks)
    override fun getUpcomingTasks(days: Int): Flow<List<Task>> {
        upcomingDaysRequested.add(days)
        return readOr(_tasks)
    }
    override fun getAllTasks(): Flow<List<Task>> = readOr(_tasks)
    override fun getTaskById(id: String): Flow<Task?> = readOr(
        MutableStateFlow(_tasks.value.find { it.id == id })
    )

    override suspend fun createTask(task: Task) {
        failIfWriteError()
        createdTasks.add(task)
        _tasks.value = _tasks.value + task
    }

    override suspend fun updateTask(task: Task) {
        failIfWriteError()
        _tasks.value = _tasks.value.map { if (it.id == task.id) task else it }
    }

    override suspend fun updateTaskStatus(id: String, status: TaskStatus) {
        failIfWriteError()
        statusUpdates.add(id to status)
    }

    override suspend fun deleteTask(id: String) {
        failIfWriteError()
        deletedTaskIds.add(id)
        _tasks.value = _tasks.value.filter { it.id != id }
    }

    override fun searchTasks(query: String): Flow<List<Task>> = readOr(_tasks)

    override fun getTasksByDateRange(start: LocalDate, end: LocalDate): Flow<List<Task>> =
        readOr(MutableStateFlow(_tasks.value.filter { task ->
            task.dueDate?.let { it >= start && it <= end } ?: false
        }))
}
