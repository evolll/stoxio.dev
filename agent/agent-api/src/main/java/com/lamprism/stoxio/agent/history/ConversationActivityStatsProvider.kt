package com.lamprism.stoxio.agent.history

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest

/**
 * Cross-user conversation activity and token statistics, kept separate from the user-scoped
 * [ConversationReader] so global reads and per-user totals are not exposed on the per-user
 * interface. Returns domain models, never persistence entities.
 *
 * @author RollW
 */
interface ConversationActivityStatsProvider {

    /**
     * Lists conversations across all users, newest first, optionally filtered by title text.
     */
    fun listAllConversations(keyword: String?, pageRequest: PageRequest): Page<ConversationSummary>

    /**
     * Lists non-deleted conversations owned by [userId], newest activity first, optionally
     * filtered by title text.
     */
    fun listConversationsForUser(userId: Long, keyword: String?, pageRequest: PageRequest): Page<ConversationSummary>

    /**
     * Returns the number of stored conversations across all users.
     */
    fun conversationCount(): Long

    /**
     * Sums token usage across every conversation owned by [userId], reading each assistant turn's
     * recorded metadata. Returns [TokenUsageSummary.EMPTY] when the user has no measured turns.
     */
    fun aggregateTokenUsage(userId: Long): TokenUsageSummary

    /**
     * Returns conversation count, message count, and token usage for [userId] in one query batch,
     * avoiding N+1 calls when a user detail dashboard loads.
     */
    fun userAgentStats(userId: Long): UserAgentStats
}
