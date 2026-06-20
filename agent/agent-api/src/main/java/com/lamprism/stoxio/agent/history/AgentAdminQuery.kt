package com.lamprism.stoxio.agent.history

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest

/**
 * Admin-facing read queries over agent data, kept separate from the user-scoped [ConversationHistory]
 * so cross-user reads (all conversations, a user's total token usage) are not exposed on the
 * per-user interface. Returns domain models, never persistence entities.
 *
 * @author RollW
 */
interface AgentAdminQuery {

    /**
     * Lists conversations across all users, newest first. For the admin console.
     */
    fun listAllConversations(pageRequest: PageRequest): Page<ConversationSummary>

    /**
     * Sums token usage across every conversation owned by [userId], reading each assistant turn's
     * recorded metadata. Returns [TokenUsageSummary.EMPTY] when the user has no measured turns.
     */
    fun aggregateTokenUsage(userId: Long): TokenUsageSummary

    /**
     * Returns conversation count, message count, and token usage for [userId] in one query batch,
     * avoiding N+1 calls when the admin detail page loads.
     */
    fun userAgentStats(userId: Long): UserAgentStats
}
