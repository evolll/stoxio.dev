package com.lamprism.stoxio.server.web.controller.advisor.model

/**
 * Request to update a conversation's mutable list-level attributes. Each field is optional; only the
 * non-null ones are applied, so the same endpoint serves both rename (title) and pin/unpin (pinned).
 *
 * @author RollW
 */
data class UpdateConversationRequest(
    val title: String? = null,
    val pinned: Boolean? = null,
)
