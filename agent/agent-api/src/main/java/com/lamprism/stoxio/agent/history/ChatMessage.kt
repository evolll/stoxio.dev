package com.lamprism.stoxio.agent.history

import java.time.Instant

/**
 * Domain object representing a stored chat message.
 *
 * @param id stable identifier
 * @param conversationId the conversation this message belongs to
 * @param role who authored the message
 * @param content ordered content blocks
 * @param createdAt when the message was recorded
 * @param parentId the parent message in the conversation tree, or null at the conversation root
 * @param activeChildId of this message's children, the one currently on the active path
 * @param onActivePath whether this message is on the conversation's current active path (the chain
 *        selected through every branch point): the rows the user sees by default
 * @param metadata token usage and flags for the message (assistant rows only; null for user rows)
 *
 * @author RollW
 */
data class ChatMessage(
    val id: String,
    val conversationId: String,
    val role: ChatMessageRole,
    val content: ChatMessageContent,
    val createdAt: Instant,
    val parentId: String? = null,
    val activeChildId: String? = null,
    val onActivePath: Boolean = true,
    val metadata: ChatMessageMetadata? = null,
)
