package com.lamprism.stoxio.agent.history

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest

/**
 * @author RollW
 */
interface ConversationHistory {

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
     * Appends a user message as a child of [parentMessageId], or (when null) at the end of the
     * conversation's current active path (a normal next turn). A non-null parent that already has user
     * children creates a new sibling edit version (a branch): the new row becomes the active child of
     * its parent and the window is recomputed so only the new active path feeds the model. The optional
     * [modelContext] is stored as model-only content and filtered from user-facing transcript views.
     */
    fun appendUser(
        conversationId: String,
        text: String,
        parentMessageId: String? = null,
        modelContext: String? = null,
    ): ChatMessage

    /**
     * Appends the assistant answer as the child of [parentUserMessageId], links that user message's
     * active child to it, and folds it into the window. Used by the streaming turn once the answer is
     * complete (or partially, on interruption).
     */
    fun appendAssistant(
        conversationId: String,
        parentUserMessageId: String,
        content: ChatMessageContent,
        metadata: ChatMessageMetadata? = null,
        status: ChatMessageStatus = ChatMessageStatus.ACTIVE,
    ): ChatMessage

    /** Appends a tool result to the active assistant message that is waiting for it. */
    fun appendToolResult(
        conversationId: String,
        toolName: String,
        askId: String?,
        toolResult: String,
    ): Boolean

    /** Appends additional blocks to the active assistant message and returns the updated message. */
    fun appendAssistantBlocks(
        conversationId: String,
        blocks: List<ContentBlock>,
        metadata: ChatMessageMetadata? = null,
    ): ChatMessage?

    fun listConversations(userId: Long): List<ConversationSummary>

    fun listConversations(userId: Long, pageRequest: PageRequest): Page<ConversationSummary>

    /**
     * Returns every ACTIVE message of [conversationId] (all branches), oldest first, each carrying its
     * branch metadata (parent/activeChild). The client rebuilds the active-path transcript, the
     * multi-version turns (grouped by parent), and the version switcher from this.
     */
    fun listMessages(conversationId: String): List<ChatMessage>

    /**
     * Switches the active branch so [messageId] becomes the selected version in its sibling group,
     * then re-materializes a valid active path through its subtree and recomputes the window. Returns
     * the new full ACTIVE tree (same shape as [listMessages]) so the caller can return it directly.
     */
    fun switchBranch(conversationId: String, messageId: String): List<ChatMessage>

    fun isOwner(conversationId: String, userId: Long): Boolean

    /**
     * Soft-marks the given messages as aborted: the rows stay in the table for audit but are dropped
     * from both the user-visible transcript and the model's memory window. Used when the user stops a
     * turn mid-generation. This is a status change, not a delete: the audit trail is preserved.
     */
    fun markAborted(messageIds: Collection<String>)

    /** Logically deletes a conversation: hidden from the list but kept in the table for audit. */
    fun deleteConversation(conversationId: String)

    /** Renames a conversation. Used by manual rename and by automatic title generation. */
    fun renameConversation(conversationId: String, title: String)

    /** Pins or unpins a conversation, moving it into / out of the pinned section of the list. */
    fun setPinned(conversationId: String, pinned: Boolean)
}
