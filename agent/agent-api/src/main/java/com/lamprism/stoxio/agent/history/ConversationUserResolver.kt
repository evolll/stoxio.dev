package com.lamprism.stoxio.agent.history

/**
 * Resolves the owner of a conversation from the conversation-scoped memory id.
 *
 * @author RollW
 */
interface ConversationUserResolver {

    fun resolveUserId(conversationId: String): Long?
}
