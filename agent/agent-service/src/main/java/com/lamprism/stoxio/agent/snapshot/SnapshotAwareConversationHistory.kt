package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.agent.history.ChatMessage
import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ChatMessageStatus
import com.lamprism.stoxio.agent.history.ContentBlock
import com.lamprism.stoxio.agent.history.ConversationHistory
import com.lamprism.stoxio.agent.history.ConversationSummary
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import org.slf4j.LoggerFactory

/**
 * Decorates conversation history to capture directive snapshots after terminal assistant persistence.
 *
 * @author RollW
 */
class SnapshotAwareConversationHistory(
    private val delegate: ConversationHistory,
    private val snapshotCapturer: DirectiveSnapshotCapturer,
) : ConversationHistory {
    private val logger = LoggerFactory.getLogger(SnapshotAwareConversationHistory::class.java)

    override fun startConversation(userId: Long, title: String): ConversationSummary =
        delegate.startConversation(userId, title)

    override fun appendInternalToolResult(
        conversationId: String,
        toolName: String,
        toolArguments: String,
        toolResult: String,
    ): ChatMessage =
        delegate.appendInternalToolResult(conversationId, toolName, toolArguments, toolResult)

    override fun appendUser(
        conversationId: String,
        text: String,
        parentMessageId: String?,
        modelContext: String?,
    ): ChatMessage = delegate.appendUser(conversationId, text, parentMessageId, modelContext)

    override fun appendAssistant(
        conversationId: String,
        parentUserMessageId: String,
        content: ChatMessageContent,
        metadata: ChatMessageMetadata?,
        status: ChatMessageStatus,
    ): ChatMessage {
        val message = delegate.appendAssistant(conversationId, parentUserMessageId, content, metadata, status)
        if (metadata != null && status == ChatMessageStatus.ACTIVE) {
            runCatching { snapshotCapturer.capture(message) }
                .onFailure { logger.warn("Failed to capture directive snapshot", it) }
        }
        return message
    }

    override fun appendToolResult(
        conversationId: String,
        toolName: String,
        askId: String?,
        toolResult: String,
    ): Boolean = delegate.appendToolResult(conversationId, toolName, askId, toolResult)

    override fun appendAssistantBlocks(
        conversationId: String,
        blocks: List<ContentBlock>,
        metadata: ChatMessageMetadata?,
    ): ChatMessage? {
        val message = delegate.appendAssistantBlocks(conversationId, blocks, metadata)
        if (message != null && metadata != null && metadata.incomplete != true) {
            runCatching { snapshotCapturer.capture(message) }
                .onFailure { logger.warn("Failed to capture directive snapshot", it) }
        }
        return message
    }

    override fun listConversations(userId: Long): List<ConversationSummary> = delegate.listConversations(userId)

    override fun listConversations(userId: Long, pageRequest: PageRequest): Page<ConversationSummary> =
        delegate.listConversations(userId, pageRequest)

    override fun listMessages(conversationId: String): List<ChatMessage> = delegate.listMessages(conversationId)

    override fun switchBranch(conversationId: String, messageId: String): List<ChatMessage> =
        delegate.switchBranch(conversationId, messageId)

    override fun isOwner(conversationId: String, userId: Long): Boolean = delegate.isOwner(conversationId, userId)

    override fun markAborted(messageIds: Collection<String>) = delegate.markAborted(messageIds)

    override fun deleteConversation(conversationId: String) = delegate.deleteConversation(conversationId)

    override fun renameConversation(conversationId: String, title: String) = delegate.renameConversation(conversationId, title)

    override fun setPinned(conversationId: String, pinned: Boolean) = delegate.setPinned(conversationId, pinned)
}
