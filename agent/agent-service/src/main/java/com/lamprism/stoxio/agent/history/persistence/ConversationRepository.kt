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
) : CommonRepository<ConversationEntity, String>(conversationDao) {

    fun findByUser(userId: Long): List<ConversationEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get<Long>(ConversationEntity_.USER_ID), userId) },
            Sort.by(Sort.Direction.DESC, ConversationEntity_.CREATE_TIME_COLUMN),
        )

    fun findByUser(userId: Long, pageRequest: PageRequest): Page<ConversationEntity> {
        val spec = { root: jakarta.persistence.criteria.Root<ConversationEntity>, _: jakarta.persistence.criteria.CriteriaQuery<*>, cb: jakarta.persistence.criteria.CriteriaBuilder ->
            cb.equal(root.get<Long>(ConversationEntity_.USER_ID), userId)
        }
        val springPage = findAll(spec, org.springframework.data.domain.PageRequest.of(pageRequest.page, pageRequest.size).withSort(Sort.by(Sort.Direction.DESC, ConversationEntity_.CREATE_TIME_COLUMN)))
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
}
