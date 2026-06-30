package com.lamprism.stoxio.agent.service

import com.lamprism.stoxio.agent.tools.ask.AskQuestion

/**
 * Thrown from the beforeToolExecution checkpoint when the model calls the user_ask tool, to pause the
 * generation for user input. Like [GenerationCancelledException] it unwinds the tool-calling loop
 * handler, before any further model round-trip; unlike a cancellation, it is not a user stop. The
 * turn is persisted as a normal completed turn whose last block is the user_ask tool_call. The user's
 * answer is appended later as that call's tool result before the assistant continues.
 *
 * Carries the question payload so the stream pipeline can both emit the questions to the client and
 * record the tool_call block with the same [askId]. The library routes this to the stream's error
 * handler, where it is recognised by type (not treated as a failure).
 *
 * @author RollW
 */
class AskUserInterruptException(
    val askId: String,
    val questions: List<AskQuestion>,
) : RuntimeException("Generation paused for user input")
