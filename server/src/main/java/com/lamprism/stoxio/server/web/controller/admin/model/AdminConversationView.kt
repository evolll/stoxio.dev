package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.agent.history.ConversationSummary
import java.time.Instant

/**
 * Admin projection of a conversation summary, including the owning user id.
 *
 * @author RollW
 */
data class AdminConversationView(
    val id: String,
    val userId: Long,
    val title: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val pinned: Boolean,
) {
    companion object {
        @JvmStatic
        fun from(summary: ConversationSummary): AdminConversationView = AdminConversationView(
            id = summary.id,
            userId = summary.userId,
            title = summary.title,
            createdAt = summary.createdAt,
            updatedAt = summary.updatedAt,
            pinned = summary.pinned,
        )
    }
}
