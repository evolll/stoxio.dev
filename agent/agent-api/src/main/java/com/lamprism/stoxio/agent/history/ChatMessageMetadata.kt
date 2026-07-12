package com.lamprism.stoxio.agent.history

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonIgnoreProperties

/**
 * Extensible metadata attached to a chat message row. Stored as a separate column for efficient
 * aggregation queries (e.g. token usage billing, model cost breakdown).
 *
 * @param incomplete set on an assistant message whose generation did not finish normally (the stream
 *        errored, timed out, or was interrupted); the stored blocks are what had been produced so far.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
data class ChatMessageMetadata(
    val modelResourceId: String? = null,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val totalTokens: Int? = null,
    val incomplete: Boolean? = null,
)
