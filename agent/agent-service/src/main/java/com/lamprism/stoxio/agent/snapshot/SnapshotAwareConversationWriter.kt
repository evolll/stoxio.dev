package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.agent.history.ChatMessage
import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ChatMessageStatus
import com.lamprism.stoxio.agent.history.ContentBlock
import com.lamprism.stoxio.agent.history.ConversationSummary
import com.lamprism.stoxio.agent.history.ConversationWriter
import org.slf4j.LoggerFactory

/**
 * Captures directive snapshots after terminal assistant persistence.
 *
 * @author RollW
 */
class SnapshotAwareConversationWriter(
    private val delegate: ConversationWriter,
    private val snapshotCapturer: DirectiveSnapshotCapturer,
) : ConversationWriter {
    private val logger = LoggerFactory.getLogger(SnapshotAwareConversationWriter::class.java)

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
            capture(message)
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
    ): ChatMessage {
        val message = delegate.appendAssistantBlocks(conversationId, blocks, metadata)
        if (metadata != null && metadata.incomplete != true) {
            capture(message)
        }
        return message
    }

    override fun switchBranch(conversationId: String, messageId: String): List<ChatMessage> =
        delegate.switchBranch(conversationId, messageId)

    override fun markAborted(messageIds: Collection<String>) = delegate.markAborted(messageIds)

    private fun capture(message: ChatMessage) {
        runCatching { snapshotCapturer.capture(message) }
            .onFailure { logger.warn("Failed to capture directive snapshot", it) }
    }
}
