package com.lamprism.stoxio.agent.history

import java.time.Instant

/**
 * Domain object representing a conversation summary. This is the service-layer model; the web layer
 * maps it to its own View type.
 *
 * @param id the stable identifier of the conversation
 * @param userId the owning user
 * @param title a short human readable label for the conversation
 * @param createdAt when the conversation was started
 * @param updatedAt the last activity time (bumped on each new message), used to sort/group the list
 * @param pinned whether the user pinned this conversation to the top of the history list
 *
 * @author RollW
 */
data class ConversationSummary(
    val id: String,
    val userId: Long,
    val title: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val pinned: Boolean,
)
