package com.markduenas.localmind.ui.review

import com.markduenas.localmind.ai.LLMParseException
import com.markduenas.localmind.ai.RuleBasedParser
import com.markduenas.localmind.data.repository.FakeNoteRepository
import com.markduenas.localmind.data.repository.FakeTaskRepository
import com.markduenas.localmind.domain.model.ParseResult
import com.markduenas.localmind.domain.model.ParsedCapture
import com.markduenas.localmind.domain.model.ParsedNote
import com.markduenas.localmind.domain.model.ParsedTask
import com.markduenas.localmind.domain.model.Priority
import com.markduenas.localmind.domain.usecase.CreateNoteUseCase
import com.markduenas.localmind.domain.usecase.CreateTaskUseCase
import com.markduenas.localmind.domain.usecase.DeferredTaskParser
import com.markduenas.localmind.domain.usecase.ParseCaptureUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class ParseReviewViewModelTest {

    // Long enough (contains " because ") that the AI enhancement step is not skipped.
    private val taskText = "call the dentist tomorrow because my tooth hurts"
    private val noteText = "interesting article about sleep; worth rereading"
    private val shortText = "buy milk tomorrow"

    private val ruleBasedParser = RuleBasedParser()
    private val taskRepository = FakeTaskRepository()
    private val noteRepository = FakeNoteRepository()
    private val llm = DeferredTaskParser()

    private val llmTask = ParsedTask(
        title = "Call dentist",
        dueDate = LocalDate(2026, 12, 11),
        dueTime = LocalTime(16, 0),
        priority = Priority.HIGH,
        tags = listOf("health"),
        originalText = taskText,
        confidence = 0.9f,
        suggestedEdits = null,
    )

    private val llmNote = ParsedNote(
        title = "Sleep article",
        body = "AI body",
        tags = listOf("reading"),
        originalText = noteText,
        confidence = 0.9f,
    )

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(aiEnabled: Boolean = true, premium: Boolean = aiEnabled) = ParseReviewViewModel(
        parseCaptureUseCase = ParseCaptureUseCase(
            taskParser = llm,
            ruleBasedParser = ruleBasedParser,
            isLLMEnabled = { aiEnabled },
            isPremium = { premium },
        ),
        createTaskUseCase = CreateTaskUseCase(taskRepository),
        createNoteUseCase = CreateNoteUseCase(noteRepository),
    )

    private fun ruleTask(text: String): ParsedTask =
        assertIs<ParsedCapture.TaskCapture>(ruleBasedParser.parse(text)).task

    private fun ruleNote(text: String): ParsedNote =
        assertIs<ParsedCapture.NoteCapture>(ruleBasedParser.parse(text)).note

    // --- Immediate (rule-based) parse ---

    @Test
    fun blankInputShowsErrorWithoutCallingModel() = runTest {
        val viewModel = createViewModel()

        viewModel.parseCapture("   ")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Input text is empty", state.error)
        assertFalse(state.isLoading)
        assertFalse(state.isEnhancing)
        assertEquals(0, llm.parseCallCount)
    }

    @Test
    fun aiDisabledFillsFieldsFromRuleParserOnly() = runTest {
        // Premium on and text complex enough for enhancement, so only the AI setting stops the model.
        val expected = ruleTask(taskText)
        val viewModel = createViewModel(aiEnabled = false, premium = true)

        viewModel.parseCapture(taskText)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.isEnhancing)
        assertEquals(CaptureType.TASK, state.captureType)
        assertEquals(taskText, state.originalText)
        assertEquals(expected, state.parsedTask)
        assertEquals(expected.title, state.editedTitle)
        assertEquals(expected.dueDate, state.editedDueDate)
        assertEquals(expected.priority, state.editedPriority)
        assertEquals("rule-immediate", state.inferenceLog?.method)
        assertIs<ParseResult.Success>(state.parseResult)
        assertEquals(0, llm.parseCallCount)
    }

    @Test
    fun noteLikeTextFillsNoteFields() = runTest {
        val expected = ruleNote(noteText)
        val viewModel = createViewModel(aiEnabled = false)

        viewModel.parseCapture(noteText)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(CaptureType.NOTE, state.captureType)
        assertNull(state.parsedTask)
        assertEquals(expected.title, state.editedTitle)
        assertEquals(expected.body, state.editedBody)
        assertNull(state.editedDueDate)
        assertEquals(Priority.MEDIUM, state.editedPriority)
    }

    // --- AI enhancement ---

    @Test
    fun showsRuleResultWhileModelIsStillWorking() = runTest {
        val viewModel = createViewModel()

        viewModel.parseCapture(taskText)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.isEnhancing)
        assertEquals(ruleTask(taskText).title, state.editedTitle)
        assertEquals(1, llm.parseCallCount)
    }

    @Test
    fun enhancementReplacesUntouchedTaskFields() = runTest {
        val viewModel = createViewModel()
        viewModel.parseCapture(taskText)
        advanceUntilIdle()

        llm.respond(ParsedCapture.TaskCapture(llmTask))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isEnhancing)
        assertEquals("Call dentist", state.editedTitle)
        assertEquals(LocalDate(2026, 12, 11), state.editedDueDate)
        assertEquals(LocalTime(16, 0), state.editedDueTime)
        assertEquals(Priority.HIGH, state.editedPriority)
        assertEquals(listOf("health"), state.editedTags)
        assertEquals(llmTask, state.parsedTask)
        assertNull(state.suggestedTitle)
        assertEquals("ai-enhance", state.inferenceLog?.method)
    }

    @Test
    fun enhancementKeepsUserEditsAndSuggestsTitle() = runTest {
        val viewModel = createViewModel()
        viewModel.parseCapture(taskText)
        advanceUntilIdle()

        viewModel.onTitleChanged("Dentist appt")
        viewModel.onPriorityChanged(Priority.LOW)
        llm.respond(ParsedCapture.TaskCapture(llmTask))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Dentist appt", state.editedTitle)
        assertEquals(Priority.LOW, state.editedPriority)
        assertEquals("Call dentist", state.suggestedTitle)
        // Fields the user did not touch still take the model's values.
        assertEquals(LocalDate(2026, 12, 11), state.editedDueDate)
        assertEquals(listOf("health"), state.editedTags)
    }

    @Test
    fun noTitleSuggestionWhenUserTitleMatchesModelIgnoringSpaces() = runTest {
        val viewModel = createViewModel()
        viewModel.parseCapture(taskText)
        advanceUntilIdle()

        viewModel.onTitleChanged("  Call dentist ")
        llm.respond(ParsedCapture.TaskCapture(llmTask))
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.suggestedTitle)
        assertEquals("  Call dentist ", viewModel.uiState.value.editedTitle)
    }

    @Test
    fun applyingSuggestedTitleUsesItAndClearsSuggestion() = runTest {
        val viewModel = createViewModel()
        viewModel.parseCapture(taskText)
        advanceUntilIdle()
        viewModel.onTitleChanged("Dentist appt")
        llm.respond(ParsedCapture.TaskCapture(llmTask))
        advanceUntilIdle()

        viewModel.applySuggestedTitle()

        assertEquals("Call dentist", viewModel.uiState.value.editedTitle)
        assertNull(viewModel.uiState.value.suggestedTitle)
    }

    @Test
    fun applySuggestedTitleWithoutSuggestionDoesNothing() = runTest {
        val viewModel = createViewModel(aiEnabled = false)
        viewModel.parseCapture(shortText)
        advanceUntilIdle()
        val before = viewModel.uiState.value

        viewModel.applySuggestedTitle()

        assertEquals(before, viewModel.uiState.value)
    }

    @Test
    fun enhancementOfOtherTypeSwitchesTypeWhenUserMadeNoEdits() = runTest {
        val viewModel = createViewModel()
        viewModel.parseCapture(taskText)
        advanceUntilIdle()

        llm.respond(ParsedCapture.NoteCapture(llmNote))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(CaptureType.NOTE, state.captureType)
        assertNull(state.parsedTask)
        assertEquals("Sleep article", state.editedTitle)
        assertEquals("AI body", state.editedBody)
        assertNull(state.editedDueDate)
        assertEquals(Priority.MEDIUM, state.editedPriority)
    }

    @Test
    fun enhancementOfOtherTypeIsIgnoredAfterUserEdits() = runTest {
        val viewModel = createViewModel()
        viewModel.parseCapture(taskText)
        advanceUntilIdle()

        viewModel.onDueTimeChanged(LocalTime(9, 0))
        llm.respond(ParsedCapture.NoteCapture(llmNote))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(CaptureType.TASK, state.captureType)
        assertEquals(ruleTask(taskText).title, state.editedTitle)
        assertEquals(LocalTime(9, 0), state.editedDueTime)
        // The model's result is still recorded for the inference log.
        assertEquals("ai-enhance", state.inferenceLog?.method)
        assertFalse(state.isEnhancing)
    }

    @Test
    fun enhancementIsIgnoredAfterUserPicksAnotherType() = runTest {
        val viewModel = createViewModel()
        viewModel.parseCapture(taskText)
        advanceUntilIdle()

        viewModel.onTypeChanged(CaptureType.NOTE)
        llm.respond(ParsedCapture.TaskCapture(llmTask))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(CaptureType.NOTE, state.captureType)
        assertEquals(ruleTask(taskText).title, state.editedTitle)
    }

    @Test
    fun noteEnhancementKeepsEditedBody() = runTest {
        assertIs<ParsedCapture.NoteCapture>(ruleBasedParser.parse(noteText))
        val viewModel = createViewModel()
        viewModel.parseCapture(noteText)
        advanceUntilIdle()

        viewModel.onBodyChanged("my own body")
        llm.respond(ParsedCapture.NoteCapture(llmNote))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("my own body", state.editedBody)
        assertEquals("Sleep article", state.editedTitle)
        assertEquals(listOf("reading"), state.editedTags)
    }

    @Test
    fun modelOutputThatFailsToParseFallsBackAndKeepsFields() = runTest {
        val expected = ruleTask(taskText)
        val viewModel = createViewModel()
        viewModel.parseCapture(taskText)
        advanceUntilIdle()

        llm.fail(
            LLMParseException(
                model = "fake-model",
                systemPrompt = null,
                userPrompt = taskText,
                rawResponse = "not json",
                durationMs = 10,
                parseError = IllegalArgumentException("bad json"),
            )
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isEnhancing)
        assertNull(state.error)
        assertEquals(expected.title, state.editedTitle)
        val fallback = assertIs<ParseResult.Fallback>(state.parseResult)
        assertEquals("bad json", fallback.reason)
        assertEquals("ai-enhance-fallback", state.inferenceLog?.method)
        assertEquals("not json", state.inferenceLog?.rawResponse)
    }

    @Test
    fun modelCrashFallsBackWithModelNameInLog() = runTest {
        val viewModel = createViewModel()
        viewModel.parseCapture(taskText)
        advanceUntilIdle()

        llm.fail(IllegalStateException("model not loaded"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertIs<ParseResult.Fallback>(state.parseResult)
        assertEquals("fake-model", state.inferenceLog?.model)
        assertEquals("model not loaded", state.inferenceLog?.error)
    }

    @Test
    fun retryParseStartsOverWithSameTextAndClearsEdits() = runTest {
        val viewModel = createViewModel(aiEnabled = false)
        viewModel.parseCapture(shortText)
        advanceUntilIdle()
        viewModel.onTitleChanged("edited")

        viewModel.retryParse()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(shortText, state.originalText)
        assertEquals(ruleTask(shortText).title, state.editedTitle)
        assertFalse(state.titleTouched)
    }

    @Test
    fun toggleInferenceLogFlipsVisibility() {
        val viewModel = createViewModel()

        viewModel.toggleInferenceLog()
        assertTrue(viewModel.uiState.value.showInferenceLog)
        viewModel.toggleInferenceLog()
        assertFalse(viewModel.uiState.value.showInferenceLog)
    }

    @Test
    fun fieldEditsMarkFieldsTouched() {
        val viewModel = createViewModel()

        viewModel.onTitleChanged("t")
        viewModel.onBodyChanged("b")
        viewModel.onDueDateChanged(null)
        viewModel.onDueTimeChanged(null)
        viewModel.onPriorityChanged(Priority.HIGH)
        viewModel.onTagsChanged(listOf("x"))
        viewModel.onTypeChanged(CaptureType.NOTE)

        val state = viewModel.uiState.value
        assertTrue(state.titleTouched && state.bodyTouched && state.dueDateTouched)
        assertTrue(state.dueTimeTouched && state.priorityTouched && state.tagsTouched && state.typeTouched)
        assertEquals(listOf("x"), state.editedTags)
    }

    // --- Saving ---

    @Test
    fun saveWithBlankTitleDoesNothing() = runTest {
        val viewModel = createViewModel(aiEnabled = false)
        viewModel.parseCapture(shortText)
        advanceUntilIdle()
        viewModel.onTitleChanged("   ")
        var saved: SaveResult? = null

        viewModel.save { saved = it }
        advanceUntilIdle()

        assertNull(saved)
        assertFalse(viewModel.uiState.value.isSaving)
        assertTrue(taskRepository.createdTasks.isEmpty())
    }

    @Test
    fun saveTaskStoresEditedValues() = runTest {
        val viewModel = createViewModel(aiEnabled = false)
        viewModel.parseCapture(shortText)
        advanceUntilIdle()
        val confidence = viewModel.uiState.value.parsedTask!!.confidence
        viewModel.onTitleChanged("Buy oat milk")
        viewModel.onDueDateChanged(LocalDate(2026, 12, 24))
        viewModel.onDueTimeChanged(LocalTime(8, 30))
        viewModel.onPriorityChanged(Priority.HIGH)
        var saved: SaveResult? = null

        viewModel.save { saved = it }
        advanceUntilIdle()

        assertEquals(SaveResult.TaskSaved(LocalDate(2026, 12, 24)), saved)
        val task = taskRepository.createdTasks.single()
        assertEquals("Buy oat milk", task.title)
        assertEquals(shortText, task.originalText)
        assertEquals(LocalDate(2026, 12, 24), task.dueDate)
        assertEquals(LocalTime(8, 30), task.dueTime)
        assertEquals(Priority.HIGH, task.priority)
        assertEquals(confidence, task.parsingConfidence)
        assertTrue(viewModel.uiState.value.isSaving)
    }

    @Test
    fun saveAsNoteAfterSwitchingType() = runTest {
        val viewModel = createViewModel(aiEnabled = false)
        viewModel.parseCapture(shortText)
        advanceUntilIdle()
        viewModel.onTypeChanged(CaptureType.NOTE)
        viewModel.onBodyChanged("remember oat milk")
        var saved: SaveResult? = null

        viewModel.save { saved = it }
        advanceUntilIdle()

        assertEquals(SaveResult.NoteSaved, saved)
        assertTrue(taskRepository.createdTasks.isEmpty())
        val note = noteRepository.createdNotes.single()
        assertEquals(ruleTask(shortText).title, note.title)
        assertEquals("remember oat milk", note.body)
        assertEquals(shortText, note.originalText)
        assertEquals(0.7f, note.parsingConfidence)
    }

    @Test
    fun saveFailureShowsErrorAndAllowsRetry() = runTest {
        val viewModel = createViewModel(aiEnabled = false)
        viewModel.parseCapture(shortText)
        advanceUntilIdle()
        taskRepository.writeError = IllegalStateException("disk full")
        var saved: SaveResult? = null

        viewModel.save { saved = it }
        advanceUntilIdle()

        assertNull(saved)
        assertFalse(viewModel.uiState.value.isSaving)
        assertEquals("disk full", viewModel.uiState.value.error)
    }
}
