package com.lamprism.stoxio.agent.history

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest

/**
 * @author RollW
 */
interface ConversationHistory {

    fun startConversation(userId: Long, title: String): ConversationSummary

    fun appendUser(conversationId: String, text: String): ChatMessage

    fun appendAssistant(
        conversationId: String,
        content: ChatMessageContent,
        metadata: ChatMessageMetadata? = null,
    ): ChatMessage

    fun listConversations(userId: Long): List<ConversationSummary>

    fun listConversations(userId: Long, pageRequest: PageRequest): Page<ConversationSummary>

    fun listMessages(conversationId: String): List<ChatMessage>

    fun isOwner(conversationId: String, userId: Long): Boolean
}
