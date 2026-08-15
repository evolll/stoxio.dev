package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.agent.context.InternalContextBlocks
import com.lamprism.stoxio.agent.history.ChatMessage
import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ContentBlockType
import com.lamprism.stoxio.agent.history.ConversationActivityStatsProvider
import com.lamprism.stoxio.agent.history.ConversationReader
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
 * Uses [ConversationActivityStatsProvider] for cross-user listing and [ConversationReader] for the
 * per-conversation message tree.
 *
 * @author RollW
 */
@AdminApi
class AdminConversationController(
    private val conversationActivityStats: ConversationActivityStatsProvider,
    private val conversationReader: ConversationReader,
) {

    @GetMapping("/conversations")
    fun list(
        @RequestParam(required = false) userId: Long?,
        @RequestParam(required = false) keyword: String?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<AdminConversationView>> {
        val pageRequest = PageRequest(page, size)
        val normalizedKeyword = keyword?.trim()?.takeIf { it.isNotEmpty() }
        val result = if (userId == null) {
            conversationActivityStats.listAllConversations(normalizedKeyword, pageRequest)
        } else {
            conversationActivityStats.listConversationsForUser(userId, normalizedKeyword, pageRequest)
        }
        val views = Page(
            content = result.content.map { AdminConversationView.from(it) },
            page = result.page,
            size = result.size,
            total = result.total,
        )
        return HttpResponse.success(views)
    }

    @GetMapping("/conversations/{conversationId}/messages")
    fun messages(
        @PathVariable conversationId: String,
    ): HttpResponse<List<ChatMessageView>> {
        val messages = conversationReader.listMessages(conversationId)
        val internalIds = messages
            .filter { InternalContextBlocks.isContextSnapshot(it) }
            .map { it.id }
            .toSet()
        return HttpResponse.success(
            messages
                .filterNot { it.id in internalIds }
                .map { toView(it, internalIds) },
        )
    }

    private fun toView(message: ChatMessage, internalIds: Set<String>): ChatMessageView = ChatMessageView(
        id = message.id,
        conversationId = message.conversationId,
        role = message.role,
        content = visibleContent(message.content),
        createdAt = message.createdAt,
        parentId = visibleParentId(message.parentId, internalIds),
        activeChildId = message.activeChildId,
        onActivePath = message.onActivePath,
        usage = message.metadata,
    )

    private fun visibleParentId(parentId: String?, internalIds: Set<String>): String? {
        if (parentId == null) {
            return null
        }
        if (parentId in internalIds) {
            return null
        }
        return parentId
    }

    private fun visibleContent(content: ChatMessageContent): ChatMessageContent =
        ChatMessageContent(content.blocks.filterNot { it.type == ContentBlockType.MODEL_CONTEXT })
}
