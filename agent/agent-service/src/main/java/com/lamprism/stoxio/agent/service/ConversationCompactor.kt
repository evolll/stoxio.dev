package com.lamprism.stoxio.agent.service

import com.lamprism.stoxio.agent.model.AiModelTier

/**
 * Compacts long conversations by folding their earlier messages into a summary, keeping the tokens
 * sent to the model bounded while the full transcript is preserved. The active summary is projected
 * over the covered prefix by the chat memory store when building the model context.
 *
 * @author RollW
 */
interface ConversationCompactor {

    /**
     * Compacts [conversationId] asynchronously if its last turn's input tokens are over the soft
     * threshold. Best effort: a failure leaves the conversation uncompacted and is retried next turn.
     */
    fun maybeCompactAsync(conversationId: String, tier: AiModelTier)

    /**
     * If the last turn's input tokens are over the hard threshold, compacts synchronously on the
     * calling thread before the next turn is sent, and returns true. Returns false (without blocking)
     * when under the threshold, when data is insufficient, or when an async compaction is already
     * running for this conversation.
     */
    fun compactNowIfOverHardLimit(conversationId: String, tier: AiModelTier): Boolean

    /**
     * Invalidates the active summary if the conversation's active path no longer matches what the
     * summary covered (after a branch switch or abort), so the next turn rebuilds context without it.
     */
    fun invalidateIfStale(conversationId: String)
}
