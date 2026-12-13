package com.markduenas.localmind.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PromptsTest {

    private val today = "2026-12-10"

    // --- System prompt selection ---

    @Test
    fun gemma3ModelsGetNoSystemPrompt() {
        assertNull(Prompts.systemPromptForModel("gemma3-270m"))
        assertNull(Prompts.systemPromptForModel("GEMMA3-1B"))
    }

    @Test
    fun qwen3ModelsGetNoThinkPrefixedSystemPrompt() {
        assertEquals("/no_think\n${Prompts.SYSTEM_PROMPT}", Prompts.systemPromptForModel("qwen3-0.6"))
        assertEquals("/no_think\n${Prompts.SYSTEM_PROMPT}", Prompts.systemPromptForModel("Qwen3-1.7"))
    }

    @Test
    fun otherOrUnknownModelsGetBaseSystemPrompt() {
        assertEquals(Prompts.SYSTEM_PROMPT, Prompts.systemPromptForModel(null))
        assertEquals(Prompts.SYSTEM_PROMPT, Prompts.systemPromptForModel("llama3.2-1b"))
        // Family prefix must include the dash: a bare "gemma3" is not treated as gemma3-*.
        assertEquals(Prompts.SYSTEM_PROMPT, Prompts.systemPromptForModel("gemma3"))
    }

    @Test
    fun baseSystemPromptDescribesJsonSchema() {
        val prompt = Prompts.SYSTEM_PROMPT
        assertTrue(prompt.startsWith("Return one JSON object only."))
        assertTrue(prompt.contains("\"due_date\":null"))
        assertTrue(prompt.contains("\"confidence\":0.0"))
        assertFalse(prompt.lines().any { it.startsWith(" ") }, "system prompt should be trimIndented")
    }

    // --- Default user prompt and type hint ---

    @Test
    fun defaultUserPromptHasDateHintAndRawTextOnSecondLine() {
        assertEquals(
            "today_date:2026-12-10 type_hint:task\ncall mom tomorrow",
            Prompts.buildUserPrompt("call mom tomorrow", today),
        )
    }

    @Test
    fun typeHintIsTaskForTimesOfDay() {
        assertTrue(Prompts.buildUserPrompt("standup 9:30", today).contains("type_hint:task"))
        assertTrue(Prompts.buildUserPrompt("lunch 12pm", today).contains("type_hint:task"))
        assertTrue(Prompts.buildUserPrompt("renew passport in 3 weeks", today).contains("type_hint:task"))
    }

    @Test
    fun typeHintIsNoteForObservationWords() {
        assertEquals(
            "today_date:2026-12-10 type_hint:note\nidea: app for birdwatchers",
            Prompts.buildUserPrompt("idea: app for birdwatchers", today),
        )
        assertTrue(Prompts.buildUserPrompt("I noticed the bakery opens late", today).contains("type_hint:note"))
    }

    @Test
    fun typeHintIsUnknownWhenNoSignalsOrTied() {
        assertTrue(Prompts.buildUserPrompt("groceries", today).contains("type_hint:unknown"))
        // One task signal ("call") and one note signal ("note") tie.
        assertTrue(Prompts.buildUserPrompt("note to call bob", today).contains("type_hint:unknown"))
    }

    @Test
    fun typeHintMatchesWholeWordsOnly() {
        // "recall" and "notebook" must not count as "call" / "note".
        assertTrue(Prompts.buildUserPrompt("recall notebook", today).contains("type_hint:unknown"))
    }

    @Test
    fun typeHintIsCaseInsensitive() {
        assertTrue(Prompts.buildUserPrompt("CALL MOM TOMORROW", today).contains("type_hint:task"))
    }

    @Test
    fun qwen3UserPromptAddsNoThinkFlag() {
        assertEquals(
            "today_date:2026-12-10 type_hint:task /no_think\ncall mom tomorrow",
            Prompts.buildUserPrompt("call mom tomorrow", today, "qwen3-0.6"),
        )
    }

    // --- Gemma3 few-shot prompt ---

    @Test
    fun gemma3UserPromptIsFewShotEndingWithInput() {
        val prompt = Prompts.buildUserPrompt("buy milk", today, "gemma3-270m")

        assertTrue(prompt.startsWith("today:2026-12-10\n"))
        assertTrue(prompt.endsWith("Input: buy milk\nOutput:"))
        assertFalse(prompt.contains("type_hint"))
        assertFalse(prompt.lines().any { it.startsWith(" ") }, "prompt should be trimIndented")
    }

    @Test
    fun gemma3ExampleUsesTomorrowWithinMonth() {
        assertGemmaTomorrow(today = "2026-12-10", expected = "2026-12-11")
    }

    @Test
    fun gemma3ExampleRollsOverMonthEnd() {
        assertGemmaTomorrow(today = "2026-01-31", expected = "2026-02-01")
        assertGemmaTomorrow(today = "2026-04-30", expected = "2026-05-01")
    }

    @Test
    fun gemma3ExampleRollsOverYearEnd() {
        assertGemmaTomorrow(today = "2026-12-31", expected = "2027-01-01")
    }

    @Test
    fun gemma3ExampleHandlesLeapYears() {
        assertGemmaTomorrow(today = "2028-02-28", expected = "2028-02-29") // divisible by 4
        assertGemmaTomorrow(today = "2028-02-29", expected = "2028-03-01")
        assertGemmaTomorrow(today = "2026-02-28", expected = "2026-03-01") // common year
        assertGemmaTomorrow(today = "2100-02-28", expected = "2100-03-01") // century, not leap
        assertGemmaTomorrow(today = "2000-02-28", expected = "2000-02-29") // divisible by 400
    }

    @Test
    fun gemma3ExampleFallsBackToTodayForMalformedDates() {
        assertGemmaTomorrow(today = "not-a-date", expected = "not-a-date")
        assertGemmaTomorrow(today = "2026-13-01", expected = "2026-13-01")
    }

    private fun assertGemmaTomorrow(today: String, expected: String) {
        val prompt = Prompts.buildUserPrompt("buy milk", today, "gemma3-270m")
        assertTrue(
            prompt.contains("\"due_date\":\"$expected\""),
            "expected tomorrow=$expected for today=$today in:\n$prompt",
        )
    }
}
