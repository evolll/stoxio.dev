package com.lamprism.stoxio.server.web.controller.advisor.model

import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ChatMessageRole
import java.time.Instant

/**
 * A chat message in the conversation tree. Carries the branch metadata the client needs to rebuild
 * the multi-version turns and the version switcher: [parentId] groups sibling edit versions (same
 * parent), [activeChildId] is the selected child, and [onActivePath] marks the rows currently shown.
 * [usage] carries the turn's token usage (assistant rows only; null for user rows). Its context token
 * field drives the context usage display.
 *
 * @author RollW
 */
data class ChatMessageView(
    val id: String,
    val conversationId: String,
    val role: ChatMessageRole,
    val content: ChatMessageContent,
    val createdAt: Instant,
    val parentId: String?,
    val activeChildId: String?,
    val onActivePath: Boolean,
    val usage: ChatMessageMetadata?,
)
