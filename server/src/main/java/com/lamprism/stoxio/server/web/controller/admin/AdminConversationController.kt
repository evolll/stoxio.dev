package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.agent.history.AgentAdminQuery
import com.lamprism.stoxio.agent.history.ChatMessage
import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ContentBlockType
import com.lamprism.stoxio.agent.history.ConversationHistory
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.AdminConversationView
import com.lamprism.stoxio.server.web.controller.advisor.model.ChatMessageView
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam

/**
 * Admin endpoints to browse all conversations across users, and drill into individual transcripts.
 * Uses [AgentAdminQuery] for cross-user listing and [ConversationHistory] for the per-conversation
 * message tree.
 *
 * @author RollW
 */
@AdminApi
class AdminConversationController(
    private val agentAdminQuery: AgentAdminQuery,
    private val conversationHistory: ConversationHistory,
) {

    @GetMapping("/conversations")
    fun list(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<AdminConversationView>> {
        val result = agentAdminQuery.listAllConversations(PageRequest(page, size))
        val views = Page(
            content = result.content.map { AdminConversationView.from(it) },
            page = result.page,
            size = result.size,
            total = result.total,
        )
        return HttpResponse.success(views)
    }

    @GetMapping("/conversations/{id}/messages")
    fun messages(
        @PathVariable id: String,
    ): HttpResponse<List<ChatMessageView>> {
        val messages = conversationHistory.listMessages(id)
        return HttpResponse.success(messages.map { toView(it) })
    }

    private fun toView(message: ChatMessage): ChatMessageView = ChatMessageView(
        id = message.id,
        conversationId = message.conversationId,
        role = message.role,
        content = visibleContent(message.content),
        createdAt = message.createdAt,
        parentId = message.parentId,
        activeChildId = message.activeChildId,
        onActivePath = message.onActivePath,
        usage = message.metadata,
    )

    private fun visibleContent(content: ChatMessageContent): ChatMessageContent =
        ChatMessageContent(content.blocks.filterNot { it.type == ContentBlockType.MODEL_CONTEXT })
}
