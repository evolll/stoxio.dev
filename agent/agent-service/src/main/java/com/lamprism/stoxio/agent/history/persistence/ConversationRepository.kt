package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import jakarta.persistence.criteria.Predicate
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Stores conversations through the shared Specification-based repository boundary.
 *
 * @author RollW
 */
@Repository
class ConversationRepository(
    conversationDao: ConversationDao,
) : CommonRepository<ConversationEntity, Long>(conversationDao) {

    fun findByUser(userId: Long, keyword: String? = null, pageRequest: PageRequest): Page<ConversationEntity> {
        val spec =
            { root: jakarta.persistence.criteria.Root<ConversationEntity>, _: jakarta.persistence.criteria.CriteriaQuery<*>, cb: jakarta.persistence.criteria.CriteriaBuilder ->
                activeOfUser(root, cb, userId, keyword)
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

    /** Non-deleted conversations of [userId], optionally filtered by title. */
    private fun activeOfUser(
        root: jakarta.persistence.criteria.Root<ConversationEntity>,
        cb: jakarta.persistence.criteria.CriteriaBuilder,
        userId: Long,
        keyword: String?,
    ): Predicate {
        val predicates = mutableListOf(
            cb.equal(root.get(ConversationEntity_.userId), userId),
            cb.isFalse(root.get(ConversationEntity_.deleted)),
        )
        addTitlePredicate(root, cb, keyword, predicates)
        return cb.and(*predicates.toTypedArray())
    }

    /**
     * Lists conversations across all users, newest first. Soft-deleted rows
     * are excluded the same way the per-user listing excludes them.
     */
    fun findAllPaged(keyword: String? = null, pageRequest: PageRequest): Page<ConversationEntity> {
        val spec =
            { root: jakarta.persistence.criteria.Root<ConversationEntity>, _: jakarta.persistence.criteria.CriteriaQuery<*>, cb: jakarta.persistence.criteria.CriteriaBuilder ->
                val predicates = mutableListOf(cb.isFalse(root.get(ConversationEntity_.deleted)))
                addTitlePredicate(root, cb, keyword, predicates)
                cb.and(*predicates.toTypedArray())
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

    private fun addTitlePredicate(
        root: jakarta.persistence.criteria.Root<ConversationEntity>,
        cb: jakarta.persistence.criteria.CriteriaBuilder,
        keyword: String?,
        predicates: MutableList<Predicate>,
    ) {
        if (!keyword.isNullOrBlank()) {
            val pattern = "%${keyword.lowercase()}%"
            predicates.add(cb.like(cb.lower(root.get(ConversationEntity_.title)), pattern))
        }
    }

    /**
     * Returns the total number of stored conversations. Exposes the protected base count so the
     * system overview can report it without reaching into persistence internals.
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
