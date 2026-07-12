package com.lamprism.stoxio.server.web.controller.advisor.model

import jakarta.validation.constraints.NotBlank

/**
 * Advisor chat request body. The user identity is taken from the authenticated token, so only the
 * question and the optional conversation to continue are supplied by the caller.
 *
 * @param question the natural-language question
 * @param conversationId an existing conversation to continue, or null to start a new one
 * @param context optional page context the user is viewing (for example the instrument on screen),
 *        so the advisor can resolve references like "this stock" without the user spelling them out
 * @param parentMessageId when editing an earlier message, the parent the new version branches off
 *        (i.e. the edited user message's own parentId, or null at the conversation root). Null for a
 *        normal next-turn send, which extends the active path.
 *
 * @author RollW
 */
data class ChatRequest(
    @field:NotBlank
    val question: String,
    val conversationId: String? = null,
    val context: String? = null,
    val parentMessageId: String? = null,
    val modelResourceId: String? = null,
)
