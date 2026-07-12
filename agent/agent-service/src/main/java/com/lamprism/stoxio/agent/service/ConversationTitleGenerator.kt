package com.lamprism.stoxio.agent.service

/**
 * Generates a short, human-readable title for a conversation from its first exchange.
 *
 * @author RollW
 */
interface ConversationTitleGenerator {

    /**
     * Generates a title for [conversationId] from the first [question] and [answer] and stores it.
     * Implementations should be best effort (failure leaves the existing title untouched).
     */
    fun generateAndStore(conversationId: String, question: String, answer: String, modelResourceId: String)
}
