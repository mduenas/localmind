package com.markduenas.localmind.domain.usecase

import com.markduenas.localmind.data.repository.NoteRepository
import com.markduenas.localmind.data.repository.TaskRepository
import com.markduenas.localmind.domain.model.CalendarItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class GetCalendarItemsUseCase(
    private val taskRepository: TaskRepository,
    private val noteRepository: NoteRepository,
) {
    /** Notes are grouped by their creation date in [timeZone] (the device zone unless a caller passes one). */
    operator fun invoke(
        start: LocalDate,
        end: LocalDate,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Flow<Map<LocalDate, List<CalendarItem>>> {
        return combine(
            taskRepository.getTasksByDateRange(start, end),
            noteRepository.getNotesByDateRange(start, end),
        ) { tasks, notes ->
            val map = mutableMapOf<LocalDate, MutableList<CalendarItem>>()
            tasks.forEach { task ->
                task.dueDate?.let { date ->
                    map.getOrPut(date) { mutableListOf() }.add(CalendarItem.TaskItem(task))
                }
            }
            notes.forEach { note ->
                val noteDate = note.createdAt.toLocalDateTime(timeZone).date
                map.getOrPut(noteDate) { mutableListOf() }.add(CalendarItem.NoteItem(note))
            }
            map.mapValues { (_, v) -> v.toList() }
        }
    }
}
