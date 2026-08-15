package com.lamprism.stoxio.agent.history.service

import com.lamprism.stoxio.agent.context.InternalContextBlocks
import com.lamprism.stoxio.agent.history.ChatMessage
import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ChatMessageRole
import com.lamprism.stoxio.agent.history.ChatMessageStatus
import com.lamprism.stoxio.agent.history.ContentBlock
import com.lamprism.stoxio.agent.history.ContentBlocks
import com.lamprism.stoxio.agent.history.ConversationOrganizer
import com.lamprism.stoxio.agent.history.ConversationReader
import com.lamprism.stoxio.agent.history.ConversationSummary
import com.lamprism.stoxio.agent.history.ConversationWriter
import com.lamprism.stoxio.agent.history.ToolCallContentBlock
import com.lamprism.stoxio.agent.history.persistence.ChatMessageEntity
import com.lamprism.stoxio.agent.history.persistence.ChatMessageRepository
import com.lamprism.stoxio.agent.history.persistence.ConversationEntity
import com.lamprism.stoxio.agent.history.persistence.ConversationRepository
import com.lamprism.stoxio.agent.service.ConversationCompactor
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.id.IdentifierGenerator
import java.time.Instant
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper

/**
 * Tree-structured conversation history. A conversation is a tree of messages linked child-to-parent by
 * [ChatMessageEntity.parentId]; sibling user messages (same parent) are the edit versions of one turn
 * (grouped by parent). Of any node's children, the one on the active path is recorded by the parent's
 * [ChatMessageEntity.activeChildId] (or, for the root group, by [ConversationEntity.activeRootMessageId]).
 * The active path (the chain followed from the root through each selected child to a leaf) is what
 * the user sees by default and the only path fed to the model; [ChatMessageRepository.setWindow] keeps
 * `included_in_window` equal to "ACTIVE and on the active path".
 *
 * @author RollW
 */
@Service
class ConversationHistoryStore(
    private val conversationRepository: ConversationRepository,
    private val chatMessageRepository: ChatMessageRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val compactor: ConversationCompactor,
    private val objectMapper: ObjectMapper,
) : ConversationReader, ConversationWriter, ConversationOrganizer {

    @Transactional
    override fun startConversation(userId: Long, title: String): ConversationSummary {
        val entity = ConversationEntity().apply {
            this.resourceId = identifierGenerator.nextId()
            this.userId = userId
            this.title = title
        }
        return conversationRepository.save(entity).toSummary()
    }

    @Transactional
    override fun appendInternalToolResult(
        conversationId: String,
        toolName: String,
        toolArguments: String,
        toolResult: String,
    ): ChatMessage {
        val resourceId = identifierGenerator.nextId()
        val callId = identifierGenerator.nextId()
        val entity = ChatMessageEntity.create(
            resourceId = resourceId,
            conversationId = conversationId,
            role = ChatMessageRole.ASSISTANT,
            content = ChatMessageContent.assistantBlocks(
                listOf(
                    ContentBlocks.toolCall(callId, toolName, toolArguments),
                    ContentBlocks.toolResult(callId, toolName, toolResult),
                )
            ),
            parentId = null,
        )
        val saved = chatMessageRepository.save(entity)
        return saved.toMessage()
    }

    @Transactional
    override fun appendUser(
        conversationId: String,
        text: String,
        parentMessageId: String?,
        modelContext: String?,
    ): ChatMessage {
        val activeWindow = chatMessageRepository.findWindow(conversationId)
        // A null parent means "extend the active path": hang the new turn off the current active leaf.
        // An explicit parent (an edit) branches off that message, creating a sibling version. Edit
        // versions of one turn are simply the user messages sharing a parent, which the transcript
        // groups by parentId, so no separate group key is stored.
        val parentId = parentMessageId ?: activePath(conversationId, activeWindow).lastOrNull()?.resourceId

        val resourceId = identifierGenerator.nextId()
        val entity = ChatMessageEntity.create(
            resourceId = resourceId,
            conversationId = conversationId,
            role = ChatMessageRole.USER,
            content = ChatMessageContent.userText(text, modelContext),
            parentId = parentId,
        )
        val saved = chatMessageRepository.save(entity)

        // Select the new version in its group: point the parent (or the conversation root) at it.
        if (parentId == null) {
            updateConversation(conversationId) { it.activeRootMessageId = resourceId }
        } else {
            updateMessage(parentId) { it.activeChildId = resourceId }
        }
        recomputeWindow(conversationId, activeWindow + saved)
        // Bump the conversation's activity time so a continued (older) conversation rises to the top of
        // the list. chat_message rows have no updated_at; the conversation row carries last-activity.
        updateConversation(conversationId) { it.updatedAt = Instant.now() }
        return saved.toMessage()
    }

    @Transactional
    override fun appendToolResult(
        conversationId: String,
        toolName: String,
        askId: String?,
        toolResult: String,
    ): Boolean {
        val row = activeAssistant(conversationId) ?: return false
        val blocks = row.content.blocks.toMutableList()
        val last = blocks.lastOrNull() as? ToolCallContentBlock ?: return false
        if (last.toolName != toolName) {
            return false
        }
        if (!askIdMatches(last, askId)) {
            return false
        }
        blocks.add(ContentBlocks.toolResult(last.toolCallId, toolName, toolResult))
        row.content = ChatMessageContent.assistantBlocks(blocks)
        chatMessageRepository.save(row)
        updateConversation(conversationId) { it.updatedAt = Instant.now() }
        return true
    }

    @Transactional
    override fun appendAssistantBlocks(
        conversationId: String,
        blocks: List<ContentBlock>,
        metadata: ChatMessageMetadata?,
    ): ChatMessage {
        val row = activeAssistant(conversationId)
            ?: throw IllegalStateException("No active assistant message was found for this conversation.")
        if (blocks.isNotEmpty()) {
            row.content = ChatMessageContent.assistantBlocks(row.content.blocks + blocks)
        }
        row.metadata = metadata ?: row.metadata
        val saved = chatMessageRepository.save(row)
        updateConversation(conversationId) { it.updatedAt = Instant.now() }
        return saved.toMessage()
    }

    @Transactional
    override fun appendAssistant(
        conversationId: String,
        parentUserMessageId: String,
        content: ChatMessageContent,
        metadata: ChatMessageMetadata?,
        status: ChatMessageStatus,
    ): ChatMessage {
        val activeWindow = if (status == ChatMessageStatus.ACTIVE) {
            chatMessageRepository.findWindow(conversationId)
        } else {
            emptyList()
        }
        val resourceId = identifierGenerator.nextId()
        val entity = ChatMessageEntity.create(
            resourceId = resourceId,
            conversationId = conversationId,
            role = ChatMessageRole.ASSISTANT,
            content = content,
            metadata = metadata,
            status = status,
            // An aborted assistant turn must not enter the model's memory window either.
            includedInWindow = status == ChatMessageStatus.ACTIVE,
            parentId = parentUserMessageId,
        )
        val saved = chatMessageRepository.save(entity)
        // Link the answer as the active child of its user message, but only for an ACTIVE answer; an
        // aborted partial answer stays off the active path so it never shows nor reaches the model.
        if (status == ChatMessageStatus.ACTIVE) {
            updateMessage(parentUserMessageId) { it.activeChildId = resourceId }
            recomputeWindow(conversationId, activeWindow + saved)
        }
        return saved.toMessage()
    }

    override fun listConversations(userId: Long, pageRequest: PageRequest): Page<ConversationSummary> {
        val page = conversationRepository.findByUser(userId, pageRequest = pageRequest)
        return Page(page.content.map { it.toSummary() }, page.page, page.size, page.total)
    }

    override fun listMessages(conversationId: String): List<ChatMessage> =
        chatMessageRepository.findAllByConversation(conversationId).map { it.toMessage() }

    @Transactional
    override fun switchBranch(conversationId: String, messageId: String): List<ChatMessage> {
        val all = chatMessageRepository.findAllByConversation(conversationId)
        val target = all.firstOrNull { it.resourceId == messageId }
            ?: return all.map { it.toMessage() }

        // 1. Select the target in its sibling group (re-point its parent / the conversation root).
        if (target.parentId == null) {
            updateConversation(conversationId) { it.activeRootMessageId = target.resourceId }
        } else {
            all.firstOrNull { it.resourceId == target.parentId }?.activeChildId = target.resourceId
        }
        // 2. Below the target, repair the active path: each node keeps its stored activeChildId when
        //    that child still exists and is ACTIVE, otherwise falls back to its newest ACTIVE child.
        repairActivePathBelow(target, all)
        chatMessageRepository.saveAll(all)
        recomputeWindow(conversationId, all)
        // The active path changed; drop the compaction summary if it no longer covers the new prefix.
        compactor.invalidateIfStale(conversationId)
        return all.map { it.toMessage() }
    }

    override fun isOwner(conversationId: String, userId: Long): Boolean =
        conversationRepository.findByResourceId(conversationId)?.userId == userId

    @Transactional
    override fun markAborted(messageIds: Collection<String>) {
        if (messageIds.isEmpty()) {
            return
        }
        // Resolve the conversation before the rows are touched (markAborted is always called with ids
        // from a single conversation: the stopped turn's user row).
        val conversationId = messageIds.firstNotNullOfOrNull {
            chatMessageRepository.findByResourceId(it)?.conversationId
        }
        chatMessageRepository.markAborted(messageIds)
        if (conversationId == null) {
            return
        }
        // An aborted row may have been its group's selected version (e.g. a stopped edit). Fall the
        // selector back to the newest still-ACTIVE sibling so the active path does not dead-end on it.
        val remaining = chatMessageRepository.findAllByConversation(conversationId)
        healSelectors(conversationId, remaining)
        recomputeWindow(conversationId, remaining)
        // Aborting may have changed the active path; invalidate a now-mismatched summary.
        compactor.invalidateIfStale(conversationId)
    }

    @Transactional
    override fun deleteConversation(conversationId: String) {
        updateConversation(conversationId) { it.deleted = true }
    }

    @Transactional
    override fun renameConversation(conversationId: String, title: String) {
        updateConversation(conversationId) { it.title = title }
    }

    @Transactional
    override fun setPinned(conversationId: String, pinned: Boolean) {
        updateConversation(conversationId) { it.pinned = pinned }
    }

    // -- Active-path helpers --

    /**
     * The active path of [conversationId], root to leaf, following each node's selected child and
     * collecting only ACTIVE rows. [rows] is the conversation's ACTIVE rows (passed in to avoid a
     * re-query when the caller already has them).
     */
    private fun activePath(
        conversationId: String,
        rows: List<ChatMessageEntity>,
    ): List<ChatMessageEntity> {
        val byId = rows.associateBy { it.resourceId }
        val rootId = conversationRepository.findByResourceId(conversationId)?.activeRootMessageId
        val path = mutableListOf<ChatMessageEntity>()
        val visited = mutableSetOf<String>()
        var current = rootId?.let { byId[it] }
        while (current != null && current.resourceId !in visited) {
            visited.add(current.resourceId)
            path.add(current)
            current = current.activeChildId?.let { byId[it] }
        }
        return path
    }

    private fun activeAssistant(conversationId: String): ChatMessageEntity? =
        activePath(conversationId, chatMessageRepository.findWindow(conversationId))
            .lastOrNull()
            ?.takeIf { it.role == ChatMessageRole.ASSISTANT }

    private fun askIdMatches(block: ToolCallContentBlock, askId: String?): Boolean {
        if (askId.isNullOrBlank()) {
            return true
        }
        return runCatching { objectMapper.readTree(block.toolArgs).path("askId").asString("") == askId }
            .getOrDefault(false)
    }

    /**
     * Walks down from [node], re-pointing each node's activeChildId to a valid ACTIVE child: keeps the
     * stored selection when it is still present and ACTIVE, otherwise picks the newest ACTIVE child (or
     * clears it at a leaf). Mutates [rows] in place; the caller persists them.
     */
    private fun repairActivePathBelow(node: ChatMessageEntity, rows: List<ChatMessageEntity>) {
        var current: ChatMessageEntity? = node
        val visited = mutableSetOf<String>()
        while (current != null && current.resourceId !in visited) {
            val node0 = current
            visited.add(node0.resourceId)
            val children = rows.filter { it.parentId == node0.resourceId }
            val stored = node0.activeChildId?.let { childId -> children.firstOrNull { it.resourceId == childId } }
            val next = stored ?: children.maxByOrNull { it.createdAt }
            node0.activeChildId = next?.resourceId
            current = next
        }
    }

    /**
     * Repairs every selector in the conversation that points at a now-missing/aborted child: each such
     * pointer (a message's activeChildId or the conversation root) falls back to the newest ACTIVE
     * child, or is cleared. Used after an abort soft-removes rows. Mutates and persists.
     */
    private fun healSelectors(conversationId: String, rows: List<ChatMessageEntity>) {
        val activeIds = rows.map { it.resourceId }.toSet()
        var changed = false
        for (row in rows) {
            val sel = row.activeChildId ?: continue
            if (sel !in activeIds) {
                row.activeChildId = rows.filter { it.parentId == row.resourceId }
                    .maxByOrNull { it.createdAt }
                    ?.resourceId
                changed = true
            }
        }
        val conversation = conversationRepository.findByResourceId(conversationId)
        if (conversation != null) {
            val rootSel = conversation.activeRootMessageId
            if (rootSel != null && rootSel !in activeIds) {
                conversation.activeRootMessageId =
                    visibleRootCandidates(rows).maxByOrNull { it.createdAt }?.resourceId
                conversationRepository.save(conversation)
            }
        }
        if (changed) {
            chatMessageRepository.saveAll(rows)
        }
    }

    /** Recomputes `included_in_window` so it equals "ACTIVE and on the active path". */
    private fun recomputeWindow(conversationId: String, rows: List<ChatMessageEntity>) {
        val pathIds = (activePath(conversationId, rows) + pinnedPrefix(rows))
            .map { it.resourceId }
            .toSet()
        chatMessageRepository.setWindow(conversationId, pathIds)
    }

    private fun pinnedPrefix(rows: List<ChatMessageEntity>): List<ChatMessageEntity> =
        rows.filter { InternalContextBlocks.isContextSnapshot(it.toMessage()) }

    private fun visibleRootCandidates(rows: List<ChatMessageEntity>): List<ChatMessageEntity> =
        rows.filter { it.parentId == null && !InternalContextBlocks.isContextSnapshot(it.toMessage()) }

    private inline fun updateMessage(
        rows: List<ChatMessageEntity>,
        messageId: String,
        mutate: (ChatMessageEntity) -> Unit,
    ) {
        val row = rows.firstOrNull { it.resourceId == messageId } ?: return
        mutate(row)
        chatMessageRepository.save(row)
    }

    private inline fun updateMessage(messageId: String, mutate: (ChatMessageEntity) -> Unit) {
        val row = chatMessageRepository.findByResourceId(messageId) ?: return
        mutate(row)
        chatMessageRepository.save(row)
    }

    private inline fun updateConversation(conversationId: String, mutate: (ConversationEntity) -> Unit) {
        val conversation = conversationRepository.findByResourceId(conversationId) ?: return
        mutate(conversation)
        conversationRepository.save(conversation)
    }
}
