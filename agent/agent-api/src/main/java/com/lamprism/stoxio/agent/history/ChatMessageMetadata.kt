package com.lamprism.stoxio.agent.history

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * Extensible metadata attached to a chat message row. Stored as a separate column for efficient
 * aggregation queries (e.g. token usage billing, model cost breakdown).
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class ChatMessageMetadata(
    val model: String? = null,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val totalTokens: Int? = null,
)
