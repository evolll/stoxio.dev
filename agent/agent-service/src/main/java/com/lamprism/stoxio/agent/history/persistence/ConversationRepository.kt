package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Stores conversations. Uses a plain EntityManager (no Spring Data) to stay consistent with the
 * base repository pattern.
 *
 * @author RollW
 */
@Repository
class ConversationRepository(
    conversationDao: ConversationDao,
) : CommonRepository<ConversationEntity, Long>(conversationDao) {

    fun findByUser(userId: Long): List<ConversationEntity> =
        findAll(
            { root, _, cb -> activeOfUser(root, cb, userId) },
            LIST_SORT,
        )

    fun findByUser(userId: Long, pageRequest: PageRequest): Page<ConversationEntity> {
        val spec =
            { root: jakarta.persistence.criteria.Root<ConversationEntity>, _: jakarta.persistence.criteria.CriteriaQuery<*>, cb: jakarta.persistence.criteria.CriteriaBuilder ->
                activeOfUser(root, cb, userId)
            }
        val springPage = findAll(
            spec,
            org.springframework.data.domain.PageRequest.of(pageRequest.page, pageRequest.size).withSort(LIST_SORT)
        )
        return Page(
            content = springPage.content,
            page = springPage.number,
            size = springPage.size,
            total = springPage.totalElements,
        )
    }

    /** Non-deleted conversations of [userId]. Deleted rows are soft-removed and never listed. */
    private fun activeOfUser(
        root: jakarta.persistence.criteria.Root<ConversationEntity>,
        cb: jakarta.persistence.criteria.CriteriaBuilder,
        userId: Long,
    ): jakarta.persistence.criteria.Predicate =
        cb.and(
            cb.equal(root.get(ConversationEntity_.userId), userId),
            cb.isFalse(root.get(ConversationEntity_.deleted)),
        )

    /**
     * Lists conversations across all users, newest first. For the admin console; soft-deleted rows
     * are excluded the same way the per-user listing excludes them.
     */
    fun findAllPaged(pageRequest: PageRequest): Page<ConversationEntity> {
        val spec =
            { root: jakarta.persistence.criteria.Root<ConversationEntity>, _: jakarta.persistence.criteria.CriteriaQuery<*>, cb: jakarta.persistence.criteria.CriteriaBuilder ->
                cb.isFalse(root.get(ConversationEntity_.deleted))
            }
        val springPage = findAll(
            spec,
            org.springframework.data.domain.PageRequest.of(pageRequest.page, pageRequest.size)
                .withSort(Sort.by(Sort.Order.desc(ConversationEntity_.UPDATED_AT))),
        )
        return Page(
            content = springPage.content,
            page = springPage.number,
            size = springPage.size,
            total = springPage.totalElements,
        )
    }

    /**
     * Returns the total number of stored conversations. Exposes the protected base count so the
     * admin overview can report it without reaching into persistence internals.
     */
    fun countAll(): Long = count()

    fun findByResourceId(resourceId: String): ConversationEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(ConversationEntity_.resourceId), resourceId)
        }.orElse(null)

    companion object {
        // Pinned conversations first, then most-recently-active first within each group. Mirrors the
        // ChatGPT-style history list (pinned section on top, the rest by last activity).
        private val LIST_SORT: Sort = Sort.by(
            Sort.Order.desc(ConversationEntity_.PINNED),
            Sort.Order.desc(ConversationEntity_.UPDATED_AT),
        )
    }
}
