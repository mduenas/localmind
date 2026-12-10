package com.markduenas.localmind.data.local

import com.markduenas.localmind.Captures
import com.markduenas.localmind.Notes
import com.markduenas.localmind.Tags
import com.markduenas.localmind.Tasks
import com.markduenas.localmind.domain.model.Priority
import com.markduenas.localmind.domain.model.Tag
import com.markduenas.localmind.domain.model.TaskStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

class MappersTest {

    private fun taskRow(
        dueDate: Long? = null,
        dueTime: Long? = null,
        priority: Long = 1,
        status: Long = 0,
        completedAt: Long? = null,
        confidence: Double? = null,
    ) = Tasks(
        id = "t1",
        title = "Call dentist",
        original_text = "call dentist",
        due_date = dueDate,
        due_time = dueTime,
        priority = priority,
        status = status,
        created_at = 1_000L,
        updated_at = 2_000L,
        completed_at = completedAt,
        parsing_confidence = confidence,
    )

    // --- Date/time column conversions ---

    @Test
    fun epochDaysConvertBothWays() {
        assertEquals(LocalDate(1970, 1, 1), epochDaysToLocalDate(0))
        assertEquals(LocalDate(1969, 12, 31), epochDaysToLocalDate(-1))
        // 2026-12-10: 56 years since 1970 incl. 14 leap days (1972..2024) = 20454 days to 2026-01-01,
        // plus 343 days into the year = 20797.
        assertEquals(20_797L, LocalDate(2026, 12, 10).toEpochDaysLong())
        assertEquals(LocalDate(2026, 12, 10), epochDaysToLocalDate(20_797))
    }

    @Test
    fun localDateRoundTripsThroughEpochDaysAcrossLeapDay() {
        val leapDay = LocalDate(2028, 2, 29)
        assertEquals(leapDay, epochDaysToLocalDate(leapDay.toEpochDaysLong()))
    }

    @Test
    fun secondOfDayConvertsBothWays() {
        assertEquals(0L, LocalTime(0, 0).toSecondOfDayLong())
        // 18:30:15 = 18*3600 + 30*60 + 15 = 66615
        assertEquals(66_615L, LocalTime(18, 30, 15).toSecondOfDayLong())
        assertEquals(LocalTime(18, 30, 15), secondsToLocalTime(66_615))
        assertEquals(LocalTime(23, 59, 59), secondsToLocalTime(86_399))
        assertEquals(LocalTime(0, 0), secondsToLocalTime(0))
    }

    @Test
    fun secondOfDayDropsSubSecondPrecision() {
        val withNanos = LocalTime(9, 5, 7, 999_000_000)
        // 9*3600 + 5*60 + 7 = 32707
        assertEquals(32_707L, withNanos.toSecondOfDayLong())
        assertEquals(LocalTime(9, 5, 7), secondsToLocalTime(withNanos.toSecondOfDayLong()))
    }

    // --- Row mappers ---

    @Test
    fun taskRowMapsAllColumns() {
        val tag = Tag(id = "g1", name = "health", color = null)
        val task = taskRow(
            dueDate = 20_797L,
            dueTime = 16 * 3600L,
            priority = 2,
            status = 1,
            completedAt = 3_000L,
            confidence = 0.75,
        ).toDomainTask(listOf(tag))

        assertEquals("t1", task.id)
        assertEquals("Call dentist", task.title)
        assertEquals("call dentist", task.originalText)
        assertEquals(LocalDate(2026, 12, 10), task.dueDate)
        assertEquals(LocalTime(16, 0), task.dueTime)
        assertEquals(Priority.HIGH, task.priority)
        assertEquals(TaskStatus.COMPLETED, task.status)
        assertEquals(listOf(tag), task.tags)
        assertEquals(Instant.fromEpochMilliseconds(1_000), task.createdAt)
        assertEquals(Instant.fromEpochMilliseconds(2_000), task.updatedAt)
        assertEquals(Instant.fromEpochMilliseconds(3_000), task.completedAt)
        assertEquals(0.75f, task.parsingConfidence)
    }

    @Test
    fun taskRowNullableColumnsMapToNull() {
        val task = taskRow().toDomainTask()

        assertNull(task.dueDate)
        assertNull(task.dueTime)
        assertNull(task.completedAt)
        assertNull(task.parsingConfidence)
        assertTrue(task.tags.isEmpty())
        assertEquals(Priority.MEDIUM, task.priority)
        assertEquals(TaskStatus.PENDING, task.status)
    }

    @Test
    fun taskRowUnknownEnumValuesFallBackToDefaults() {
        val task = taskRow(priority = 9, status = 9).toDomainTask()

        assertEquals(Priority.MEDIUM, task.priority)
        assertEquals(TaskStatus.PENDING, task.status)
    }

    @Test
    fun noteRowMapsAllColumns() {
        val note = Notes(
            id = "n1",
            title = "Sleep",
            body = "Article about sleep",
            original_text = "interesting article about sleep",
            created_at = 5_000L,
            updated_at = 6_000L,
            parsing_confidence = null,
        ).toDomainNote()

        assertEquals("n1", note.id)
        assertEquals("Sleep", note.title)
        assertEquals("Article about sleep", note.body)
        assertEquals("interesting article about sleep", note.originalText)
        assertEquals(Instant.fromEpochMilliseconds(5_000), note.createdAt)
        assertEquals(Instant.fromEpochMilliseconds(6_000), note.updatedAt)
        assertNull(note.parsingConfidence)
    }

    @Test
    fun tagRowMapsAllColumns() {
        assertEquals(
            Tag(id = "g1", name = "work", color = 0xFF00FF00),
            Tags(id = "g1", name = "work", color = 0xFF00FF00).toDomainTag(),
        )
    }

    @Test
    fun captureProcessedFlagIsAnyNonZeroValue() {
        fun capture(processed: Long) = Captures(
            id = "c1",
            raw_text = "buy milk",
            audio_path = null,
            created_at = 7_000L,
            processed = processed,
        ).toDomainCapture()

        assertFalse(capture(0).processed)
        assertTrue(capture(1).processed)
        assertTrue(capture(2).processed)
        assertEquals("buy milk", capture(0).rawText)
        assertNull(capture(0).audioPath)
        assertEquals(Instant.fromEpochMilliseconds(7_000), capture(0).createdAt)
    }
}
