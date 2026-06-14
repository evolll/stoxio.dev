package com.lamprism.stoxio.agent.history

import java.time.OffsetDateTime

/**
 * Domain object representing a stored chat message.
 *
 * @param id stable identifier
 * @param conversationId the conversation this message belongs to
 * @param role "user" or "assistant"
 * @param content ordered content blocks
 * @param createdAt when the message was recorded
 *
 * @author RollW
 */
data class ChatMessage(
    val id: String,
    val conversationId: String,
    val role: String,
    val content: ChatMessageContent,
    val createdAt: OffsetDateTime,
)
