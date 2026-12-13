package com.markduenas.localmind.domain.usecase

import com.markduenas.localmind.data.repository.FakeNoteRepository
import com.markduenas.localmind.domain.model.ParsedNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class CreateNoteUseCaseTest {

    private val repository = FakeNoteRepository()
    private val useCase = CreateNoteUseCase(repository)

    private val parsed = ParsedNote(
        title = "Cities feel slower",
        body = "travel note - cities feel slower outside tourist zones",
        tags = listOf("travel"),
        originalText = "travel note - cities feel slower outside tourist zones",
        confidence = 0.8f,
    )

    @Test
    fun savesNoteBuiltFromParsedFields() = runBlocking {
        val note = useCase(parsed)

        assertEquals(listOf(note), repository.createdNotes)
        assertEquals("Cities feel slower", note.title)
        assertEquals(parsed.body, note.body)
        assertEquals(parsed.originalText, note.originalText)
        assertEquals(0.8f, note.parsingConfidence)
    }

    @Test
    fun newNoteHasMatchingCreatedAndUpdatedTimes() = runBlocking {
        val note = useCase(parsed)

        assertEquals(note.createdAt, note.updatedAt)
    }

    @Test
    fun parsedTagsAreNotAttachedToNote() = runBlocking {
        // Tags are stored separately; the use case creates the note without them.
        val note = useCase(parsed)

        assertTrue(note.tags.isEmpty())
    }

    @Test
    fun eachNoteGetsAUniqueId() = runBlocking {
        val first = useCase(parsed)
        val second = useCase(parsed)

        assertTrue(first.id.isNotBlank())
        assertNotEquals(first.id, second.id)
    }
}
