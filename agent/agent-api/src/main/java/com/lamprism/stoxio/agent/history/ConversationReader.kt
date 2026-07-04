package com.lamprism.stoxio.agent.history

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest

/**
 * Read boundary for conversation summaries, transcripts, and ownership checks.
 *
 * @author RollW
 */
interface ConversationReader {
    fun listConversations(userId: Long): List<ConversationSummary>

    fun listConversations(userId: Long, pageRequest: PageRequest): Page<ConversationSummary>

    /**
     * Returns every ACTIVE message of [conversationId] (all branches), oldest first, each carrying its
     * branch metadata (parent/activeChild). The client rebuilds the active-path transcript, the
     * multi-version turns, and the version switcher from this.
     */
    fun listMessages(conversationId: String): List<ChatMessage>

    fun isOwner(conversationId: String, userId: Long): Boolean
}
