package com.lamprism.stoxio.agent.service

import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.model.AiModelTier

/**
 * Context handed to a [PostTurnHook] after one conversation turn has completed and been persisted.
 *
 * @param userId the owner of the conversation
 * @param conversationId the conversation the turn belongs to
 * @param isNewConversation true when this turn was the conversation's first (no prior id was supplied)
 * @param question the user's question for this turn
 * @param answerText the assistant's final text answer for this turn (tool/thinking output excluded)
 * @param metadata token usage and flags for the turn, when available
 * @param tier the model tier used for this turn
 *
 * @author RollW
 */
data class PostTurnContext(
    val userId: Long,
    val conversationId: String,
    val isNewConversation: Boolean,
    val question: String,
    val answerText: String,
    val metadata: ChatMessageMetadata?,
    val tier: AiModelTier = AiModelTier.FREE,
)
