package com.lamprism.stoxio.agent.context.usage

/**
 * Estimates the token occupancy of a conversation's projected model context.
 *
 * @author RollW
 */
interface ConversationContextUsageEstimator {

    fun estimate(conversationId: String, modelResourceId: String): Int?
}
