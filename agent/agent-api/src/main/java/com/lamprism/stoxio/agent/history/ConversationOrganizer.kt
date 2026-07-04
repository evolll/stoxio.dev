package com.lamprism.stoxio.agent.history

/**
 * User-facing commands for organizing conversations in the conversation list.
 *
 * @author RollW
 */
interface ConversationOrganizer {
    fun deleteConversation(conversationId: String)

    fun renameConversation(conversationId: String, title: String)

    fun setPinned(conversationId: String, pinned: Boolean)
}
