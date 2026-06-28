package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.agent.history.ChatMessageStatus
import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/**
 * Stores chat messages. Uses a plain EntityManager (no Spring Data) to stay consistent with the
 * base repository pattern.
 *
 * @author RollW
 */
@Repository
class ChatMessageRepository(
    chatMessageDao: ChatMessageDao,
) : CommonRepository<ChatMessageEntity, Long>(chatMessageDao) {

    /**
     * Returns the user-visible transcript for [conversationId], oldest first. Aborted rows are kept
     * in the table for audit but excluded here, so a stopped turn never shows in the conversation.
     */
    fun findByConversation(conversationId: String): List<ChatMessageEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(ChatMessageEntity_.conversationId), conversationId),
                    cb.equal(root.get(ChatMessageEntity_.status), ChatMessageStatus.ACTIVE),
                )
            },
            Sort.by(Sort.Direction.ASC, ChatMessageEntity_.CREATED_AT),
        )

    /**
     * Returns every ACTIVE row across the given [conversationIds] in one query. Used by the admin
     * token aggregation, which sums message metadata over all of a user's conversations; returns an
     * empty list for an empty input rather than issuing a degenerate query.
     */
    fun findByConversationIds(conversationIds: Collection<String>): List<ChatMessageEntity> {
        if (conversationIds.isEmpty()) {
            return emptyList()
        }
        return findAll(
            { root, _, cb ->
                cb.and(
                    root.get(ChatMessageEntity_.conversationId).`in`(conversationIds),
                    cb.equal(root.get(ChatMessageEntity_.status), ChatMessageStatus.ACTIVE),
                )
            },
            Sort.by(Sort.Direction.ASC, ChatMessageEntity_.CREATED_AT),
        )
    }

    /**
     * Returns the rows that still belong to the live window for [conversationId], oldest first. This
     * is the source the langchain4j chat memory window is rebuilt from. Aborted rows are excluded so a
     * stopped turn never leaks into the model's context.
     */
    fun findWindow(conversationId: String): List<ChatMessageEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(ChatMessageEntity_.conversationId), conversationId),
                    cb.isTrue(root.get(ChatMessageEntity_.includedInWindow)),
                    cb.equal(root.get(ChatMessageEntity_.status), ChatMessageStatus.ACTIVE),
                )
            },
            Sort.by(Sort.Direction.ASC, ChatMessageEntity_.CREATED_AT),
        )

    /**
     * Drops [conversationId] out of the live window by clearing the flag on its rows. The rows stay
     * in the table so the transcript is preserved.
     */
    @Transactional
    fun clearWindow(conversationId: String) {
        val window = findWindow(conversationId)
        if (window.isEmpty()) {
            return
        }
        window.forEach { it.includedInWindow = false }
        saveAll(window)
    }

    /**
     * Returns every ACTIVE row of [conversationId], oldest first, regardless of window membership.
     * This is the source for building the conversation tree and walking the active path; window
     * filtering is applied by the active-path logic, not here.
     */
    fun findAllByConversation(conversationId: String): List<ChatMessageEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(ChatMessageEntity_.conversationId), conversationId),
                    cb.equal(root.get(ChatMessageEntity_.status), ChatMessageStatus.ACTIVE),
                )
            },
            Sort.by(Sort.Direction.ASC, ChatMessageEntity_.CREATED_AT),
        )

    /**
     * Sets `included_in_window` across the conversation so it equals "ACTIVE and on the active path":
     * every ACTIVE row whose resource id is in [activePathIds] is included, all other ACTIVE rows are dropped.
     * Centralizes the window-materialization that keeps the model's memory free of off-path edit
     * versions; called by the branch logic after every append and every branch switch.
     */
    @Transactional
    fun setWindow(conversationId: String, activePathIds: Set<String>) {
        val rows = findAllByConversation(conversationId)
        if (rows.isEmpty()) {
            return
        }
        rows.forEach { it.includedInWindow = it.resourceId in activePathIds }
        saveAll(rows)
    }

    /**
     * Marks the given rows as aborted (a soft status: the rows stay in the table for audit) and
     * drops them from the live window, so a stopped turn shows in neither the transcript nor the
     * model's context. Not a delete: the audit trail is preserved.
     */
    @Transactional
    fun markAborted(messageIds: Collection<String>) {
        if (messageIds.isEmpty()) {
            return
        }
        val rows = findByResourceIds(messageIds)
        if (rows.isEmpty()) {
            return
        }
        rows.forEach {
            it.status = ChatMessageStatus.ABORTED
            it.includedInWindow = false
        }
        saveAll(rows)
    }

    fun findByResourceId(resourceId: String): ChatMessageEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(ChatMessageEntity_.resourceId), resourceId)
        }.orElse(null)

    private fun findByResourceIds(resourceIds: Collection<String>): List<ChatMessageEntity> =
        findAll { root, _, _ ->
            root.get(ChatMessageEntity_.resourceId).`in`(resourceIds)
        }
}
