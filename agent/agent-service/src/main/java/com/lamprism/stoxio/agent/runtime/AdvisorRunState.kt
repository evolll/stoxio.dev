package com.lamprism.stoxio.agent.runtime

import dev.langchain4j.model.output.TokenUsage

/**
 * Mutable state for one advisor runtime invocation.
 *
 * @author RollW
 */
internal class AdvisorRunState(
    val modelResourceId: String,
    val parentUserMessageId: String?,
    val userMessageOverride: String?,
    var assistantStarted: Boolean,
) {

    var tokenUsage: TokenUsage? = null
    var currentResponseBlocksPersisted: Boolean = false
    val answerText: StringBuilder = StringBuilder()
}
