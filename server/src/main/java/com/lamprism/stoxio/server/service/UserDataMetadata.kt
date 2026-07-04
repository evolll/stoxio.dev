package com.lamprism.stoxio.server.service

/**
 * Aggregate counts and token usage for one user.
 *
 * @author RollW
 */
data class UserDataMetadata(
    val conversationCount: Long,
    val messageCount: Long,
    val holdingCount: Long,
    val watchlistCount: Long,
    val memoryCount: Long,
    val invitationUsageCount: Long,
    val tokenUsage: TokenUsageMetadata,
)
