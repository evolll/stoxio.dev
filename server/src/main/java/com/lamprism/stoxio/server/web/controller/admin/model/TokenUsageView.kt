package com.lamprism.stoxio.server.web.controller.admin.model

/**
 * Token usage summed over a user's conversations. [measuredTurns] is the number of assistant turns
 * that reported usage, so the admin can tell how much of the history is actually measured.
 *
 * @author RollW
 */
data class TokenUsageView(
    val inputTokens: Long,
    val outputTokens: Long,
    val totalTokens: Long,
    val measuredTurns: Long,
)
