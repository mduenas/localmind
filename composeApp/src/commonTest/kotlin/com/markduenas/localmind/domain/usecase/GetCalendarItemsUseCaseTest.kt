package com.markduenas.localmind.domain.usecase

import app.cash.turbine.test
import com.markduenas.localmind.data.repository.FakeNoteRepository
import com.markduenas.localmind.data.repository.FakeTaskRepository
import com.markduenas.localmind.data.repository.testNote
import com.markduenas.localmind.data.repository.testTask
import com.markduenas.localmind.domain.model.CalendarItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

class GetCalendarItemsUseCaseTest {

    private val taskRepository = FakeTaskRepository()
    private val noteRepository = FakeNoteRepository()
    private val useCase = GetCalendarItemsUseCase(taskRepository, noteRepository)

    private val start = LocalDate(2026, 12, 1)
    private val end = LocalDate(2026, 12, 31)

    // A named zone behind UTC (UTC-7 in December), so local and UTC dates differ late in the
    // evening whatever zone the test host runs in.
    private val zone = TimeZone.of("America/Denver")

    /** Builds an instant at the given local wall-clock time in [zone]. */
    private fun localInstant(date: LocalDate, hour: Int) =
        LocalDateTime(date, LocalTime(hour, 0)).toInstant(zone)

    @Test
    fun emptyRepositoriesGiveEmptyMap() = runBlocking {
        useCase(start, end, zone).test {
            assertTrue(awaitItem().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun tasksAreGroupedByDueDate() = runBlocking {
        val day5a = testTask(id = "a", dueDate = LocalDate(2026, 12, 5))
        val day5b = testTask(id = "b", dueDate = LocalDate(2026, 12, 5))
        val day20 = testTask(id = "c", dueDate = LocalDate(2026, 12, 20))
        taskRepository.seed(day5a, day5b, day20)

        useCase(start, end, zone).test {
            val map = awaitItem()
            assertEquals(
                listOf(CalendarItem.TaskItem(day5a), CalendarItem.TaskItem(day5b)),
                map[LocalDate(2026, 12, 5)],
            )
            assertEquals(listOf(CalendarItem.TaskItem(day20)), map[LocalDate(2026, 12, 20)])
            assertEquals(2, map.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun tasksWithoutDueDateAreLeftOut() = runBlocking {
        taskRepository.seed(testTask(id = "undated", dueDate = null))

        useCase(start, end, zone).test {
            assertTrue(awaitItem().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun notesAreGroupedByLocalCreationDateEvenLateAtNight() = runBlocking {
        // 23:00 on the 7th in Denver is 06:00 on the 8th in UTC; the note must stay on the 7th.
        val createdAt = localInstant(LocalDate(2026, 12, 7), hour = 23)
        assertEquals(LocalDate(2026, 12, 8), createdAt.toLocalDateTime(TimeZone.UTC).date)
        val note = testNote(createdAt = createdAt)
        noteRepository.seed(note)

        useCase(start, end, zone).test {
            assertEquals(mapOf(LocalDate(2026, 12, 7) to listOf(CalendarItem.NoteItem(note))), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun taskAndNoteOnSameDayShareOneEntryWithTasksFirst() = runBlocking {
        val day = LocalDate(2026, 12, 15)
        val note = testNote(createdAt = localInstant(day, hour = 9))
        val task = testTask(dueDate = day)
        noteRepository.seed(note)
        taskRepository.seed(task)

        useCase(start, end, zone).test {
            assertEquals(
                listOf(CalendarItem.TaskItem(task), CalendarItem.NoteItem(note)),
                awaitItem()[day],
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun updatesWhenNotesChange() = runBlocking {
        useCase(start, end, zone).test {
            assertTrue(awaitItem().isEmpty())

            val note = testNote(createdAt = localInstant(LocalDate(2026, 12, 3), hour = 12))
            noteRepository.seed(note)

            assertEquals(listOf(CalendarItem.NoteItem(note)), awaitItem()[LocalDate(2026, 12, 3)])
            cancelAndIgnoreRemainingEvents()
        }
    }
}
