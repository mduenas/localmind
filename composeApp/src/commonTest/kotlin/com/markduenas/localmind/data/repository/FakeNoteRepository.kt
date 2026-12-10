package com.markduenas.localmind.data.repository

import com.markduenas.localmind.domain.model.Note
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.LocalDate

class FakeNoteRepository : NoteRepository {

    val createdNotes = mutableListOf<Note>()
    val deletedNoteIds = mutableListOf<String>()

    /** When set, every write (create/update/delete) throws this. */
    var writeError: Exception? = null

    /** When set, every read flow fails with this. */
    var readError: Exception? = null

    private val _notes = MutableStateFlow<List<Note>>(emptyList())

    /** Puts notes into the store without recording them as created. */
    fun seed(vararg notes: Note) {
        _notes.value = _notes.value + notes
    }

    private fun <T> readOr(source: Flow<T>): Flow<T> =
        readError?.let { error -> flow { throw error } } ?: source

    private fun failIfWriteError() {
        writeError?.let { throw it }
    }

    override fun getAllNotes(): Flow<List<Note>> = readOr(_notes)
    override fun getNoteById(id: String): Flow<Note?> = readOr(
        MutableStateFlow(_notes.value.find { it.id == id })
    )

    override suspend fun createNote(note: Note) {
        failIfWriteError()
        createdNotes.add(note)
        _notes.value = _notes.value + note
    }

    override suspend fun updateNote(note: Note) {
        failIfWriteError()
        _notes.value = _notes.value.map { if (it.id == note.id) note else it }
    }

    override suspend fun deleteNote(id: String) {
        failIfWriteError()
        deletedNoteIds.add(id)
        _notes.value = _notes.value.filter { it.id != id }
    }

    override fun getNotesByDateRange(start: LocalDate, end: LocalDate): Flow<List<Note>> = readOr(_notes)

    override fun searchNotes(query: String): Flow<List<Note>> = readOr(_notes)
}
