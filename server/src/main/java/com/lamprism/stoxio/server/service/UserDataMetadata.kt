package com.lamprism.stoxio.server.service

/**
 * Aggregate counts and token usage for one user, backing the admin user-detail header. Each count is
 * the size of a related-data collection the admin can drill into.
 *
 * @author RollW
 */
data class UserDataMetadata(
    val conversationCount: Long,
    val messageCount: Long,
    val holdingCount: Long,
    val transactionCount: Long,
    val watchlistCount: Long,
    val memoryCount: Long,
    val invitationUsageCount: Long,
    val tokenUsage: TokenUsageMetadata,
)
