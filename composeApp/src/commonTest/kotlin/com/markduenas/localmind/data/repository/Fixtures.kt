package com.markduenas.localmind.data.repository

import com.markduenas.localmind.domain.model.Note
import com.markduenas.localmind.domain.model.Priority
import com.markduenas.localmind.domain.model.Task
import com.markduenas.localmind.domain.model.TaskStatus
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

private val FIXED_INSTANT = Instant.fromEpochMilliseconds(1_765_000_000_000)

fun testTask(
    id: String = "task-1",
    title: String = "Buy milk",
    dueDate: LocalDate? = null,
    status: TaskStatus = TaskStatus.PENDING,
    priority: Priority = Priority.MEDIUM,
) = Task(
    id = id,
    title = title,
    originalText = title.lowercase(),
    dueDate = dueDate,
    dueTime = null,
    priority = priority,
    status = status,
    tags = emptyList(),
    createdAt = FIXED_INSTANT,
    updatedAt = FIXED_INSTANT,
    completedAt = null,
    parsingConfidence = null,
)

fun testNote(
    id: String = "note-1",
    title: String = "Sleep article",
    createdAt: Instant = FIXED_INSTANT,
) = Note(
    id = id,
    title = title,
    body = "$title body",
    originalText = title.lowercase(),
    tags = emptyList(),
    createdAt = createdAt,
    updatedAt = createdAt,
    parsingConfidence = null,
)
