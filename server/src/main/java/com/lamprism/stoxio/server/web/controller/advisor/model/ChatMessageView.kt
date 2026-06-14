package com.lamprism.stoxio.server.web.controller.advisor.model

import com.lamprism.stoxio.agent.history.ChatMessageContent
import java.time.OffsetDateTime

/**
 * @author RollW
 */
data class ChatMessageView(
    val id: String,
    val conversationId: String,
    val role: String,
    val content: ChatMessageContent,
    val createdAt: OffsetDateTime,
)
