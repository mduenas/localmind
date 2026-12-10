package com.markduenas.localmind.domain.usecase

import com.markduenas.localmind.ai.InferenceLog
import com.markduenas.localmind.ai.ParseOutput
import com.markduenas.localmind.ai.TaskParser
import com.markduenas.localmind.domain.model.ParsedCapture
import kotlinx.coroutines.CompletableDeferred

/**
 * LLM parser stand-in whose answer the test supplies later, so a test can act
 * (e.g. edit fields) while the "model" is still working.
 */
class DeferredTaskParser : TaskParser(null) {
    private var pending = CompletableDeferred<ParsedCapture>()
    var parseCallCount: Int = 0
        private set

    fun respond(capture: ParsedCapture) {
        pending.complete(capture)
    }

    fun fail(error: Throwable) {
        pending.completeExceptionally(error)
    }

    /** Lets a second parse call wait for a fresh answer. */
    fun reset() {
        pending = CompletableDeferred()
    }

    override fun currentModelForLogging(): String = "fake-model"

    override suspend fun parse(rawText: String): ParseOutput {
        parseCallCount++
        val capture = pending.await()
        val log = InferenceLog(
            model = "fake-model",
            systemPrompt = null,
            userPrompt = rawText,
            rawResponse = "{}",
            durationMs = 42,
            method = "llm",
        )
        return ParseOutput(capture, log)
    }
}
