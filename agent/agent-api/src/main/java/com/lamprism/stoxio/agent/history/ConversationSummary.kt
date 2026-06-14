package com.lamprism.stoxio.agent.history

import java.time.OffsetDateTime

/**
 * Domain object representing a conversation summary. This is the service-layer model; the web layer
 * maps it to its own View type.
 *
 * @param id the stable identifier of the conversation
 * @param userId the owning user
 * @param title a short human readable label for the conversation
 * @param createdAt when the conversation was started
 *
 * @author RollW
 */
data class ConversationSummary(
    val id: String,
    val userId: Long,
    val title: String,
    val createdAt: OffsetDateTime,
)
