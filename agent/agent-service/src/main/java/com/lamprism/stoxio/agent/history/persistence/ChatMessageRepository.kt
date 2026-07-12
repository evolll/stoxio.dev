package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.agent.history.ChatMessageStatus
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.data.CommonRepository
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
import org.springframework.data.domain.PageRequest as SpringPageRequest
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

    @PersistenceContext
    private lateinit var entityManager: EntityManager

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
     * Returns an ACTIVE message page across the given [conversationIds]. Used by token aggregation
     * so long-lived accounts are summarized without materializing their entire message history.
     */
    fun findByConversationIds(conversationIds: Collection<String>, pageRequest: PageRequest): Page<ChatMessageEntity> {
        if (conversationIds.isEmpty()) {
            return Page(emptyList(), pageRequest.page, pageRequest.size, 0)
        }
        val springPage = findAll(
            { root, _, cb ->
                cb.and(
                    root.get(ChatMessageEntity_.conversationId).`in`(conversationIds),
                    cb.equal(root.get(ChatMessageEntity_.status), ChatMessageStatus.ACTIVE),
                )
            },
            SpringPageRequest.of(pageRequest.page, pageRequest.size, MESSAGE_SORT),
        )
        return Page(springPage.content, springPage.number, springPage.size, springPage.totalElements)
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
        setWindow(conversationId, emptySet())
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
        excludeInactiveWindowRows(conversationId, activePathIds)
        includeActivePathRows(conversationId, activePathIds)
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

    private fun excludeInactiveWindowRows(conversationId: String, activePathIds: Set<String>) {
        val criteriaBuilder = entityManager.criteriaBuilder
        val update = criteriaBuilder.createCriteriaUpdate(ChatMessageEntity::class.java)
        val root = update.from(ChatMessageEntity::class.java)
        update.set(root.get<Boolean>(ChatMessageEntity_.includedInWindow), false)
        val predicates = mutableListOf(
            criteriaBuilder.equal(root.get(ChatMessageEntity_.conversationId), conversationId),
            criteriaBuilder.equal(root.get(ChatMessageEntity_.status), ChatMessageStatus.ACTIVE),
            criteriaBuilder.isTrue(root.get(ChatMessageEntity_.includedInWindow)),
        )
        if (activePathIds.isNotEmpty()) {
            predicates.add(criteriaBuilder.not(root.get<String>(ChatMessageEntity_.resourceId).`in`(activePathIds)))
        }
        update.where(criteriaBuilder.and(*predicates.toTypedArray()))
        entityManager.createQuery(update).executeUpdate()
    }

    private fun includeActivePathRows(conversationId: String, activePathIds: Set<String>) {
        if (activePathIds.isEmpty()) {
            return
        }
        val criteriaBuilder = entityManager.criteriaBuilder
        val update = criteriaBuilder.createCriteriaUpdate(ChatMessageEntity::class.java)
        val root = update.from(ChatMessageEntity::class.java)
        update.set(root.get<Boolean>(ChatMessageEntity_.includedInWindow), true)
        update.where(
            criteriaBuilder.and(
                criteriaBuilder.equal(root.get(ChatMessageEntity_.conversationId), conversationId),
                criteriaBuilder.equal(root.get(ChatMessageEntity_.status), ChatMessageStatus.ACTIVE),
                criteriaBuilder.isFalse(root.get(ChatMessageEntity_.includedInWindow)),
                root.get<String>(ChatMessageEntity_.resourceId).`in`(activePathIds),
            ),
        )
        entityManager.createQuery(update).executeUpdate()
    }

    companion object {
        private val MESSAGE_SORT = Sort.by(
            Sort.Direction.ASC,
            ChatMessageEntity_.CREATED_AT,
            ChatMessageEntity_.ID,
        )
    }
}
