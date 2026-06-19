package com.lamprism.stoxio.server.web.controller.advisor.model

import java.time.Instant

/**
 * Web-layer projection of a conversation summary. This is the view returned to the client; the
 * service layer returns domain objects, and the controller maps them to this view.
 *
 * @author RollW
 */
data class ConversationView(
    val id: String,
    val title: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val pinned: Boolean,
)
