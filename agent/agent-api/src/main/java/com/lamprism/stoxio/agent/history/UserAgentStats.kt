package com.lamprism.stoxio.agent.history

/**
 * Aggregate agent statistics for one user: conversation and message counts plus token usage. Returned
 * by [ConversationActivityStatsProvider] so user detail dashboards get all agent-side numbers in one
 * call.
 *
 * @author RollW
 */
data class UserAgentStats(
    val conversationCount: Long,
    val messageCount: Long,
    val tokenUsage: TokenUsageSummary,
)
