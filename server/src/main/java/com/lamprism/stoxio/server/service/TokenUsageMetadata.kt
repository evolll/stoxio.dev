package com.lamprism.stoxio.server.service

/**
 * Token usage summed over a user's conversations: input, output, total, and the number of assistant
 * turns that reported usage. Aggregated in the application layer from each message's metadata, so it
 * needs no database JSON functions and stays portable across databases.
 *
 * @author RollW
 */
data class TokenUsageMetadata(
    val inputTokens: Long,
    val outputTokens: Long,
    val totalTokens: Long,
    val measuredTurns: Long,
)
