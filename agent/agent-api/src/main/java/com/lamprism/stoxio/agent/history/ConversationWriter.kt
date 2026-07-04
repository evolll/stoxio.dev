package com.lamprism.stoxio.agent.history

/**
 * Write boundary for model-visible conversation turns and branch state.
 *
 * @author RollW
 */
interface ConversationWriter {
    fun startConversation(userId: Long, title: String): ConversationSummary

    /**
     * Appends an internal assistant message that carries a synthetic tool call and result. The row is
     * part of the model window but filtered from user-facing transcript views.
     */
    fun appendInternalToolResult(
        conversationId: String,
        toolName: String,
        toolArguments: String,
        toolResult: String,
    ): ChatMessage

    /**
     * Appends a user message as a child of [parentMessageId], or at the end of the current active path
     * when [parentMessageId] is null.
     */
    fun appendUser(
        conversationId: String,
        text: String,
        parentMessageId: String? = null,
        modelContext: String? = null,
    ): ChatMessage

    /**
     * Appends the assistant answer as the child of [parentUserMessageId], links that user message's
     * active child to it, and folds it into the model window.
     */
    fun appendAssistant(
        conversationId: String,
        parentUserMessageId: String,
        content: ChatMessageContent,
        metadata: ChatMessageMetadata? = null,
        status: ChatMessageStatus = ChatMessageStatus.ACTIVE,
    ): ChatMessage

    fun appendToolResult(
        conversationId: String,
        toolName: String,
        askId: String?,
        toolResult: String,
    ): Boolean

    fun appendAssistantBlocks(
        conversationId: String,
        blocks: List<ContentBlock>,
        metadata: ChatMessageMetadata? = null,
    ): ChatMessage

    /**
     * Switches the active branch so [messageId] becomes the selected version in its sibling group.
     */
    fun switchBranch(conversationId: String, messageId: String): List<ChatMessage>

    /**
     * Soft-marks the given messages as aborted. Rows stay for audit but are dropped from transcript
     * views and the model window.
     */
    fun markAborted(messageIds: Collection<String>)
}
