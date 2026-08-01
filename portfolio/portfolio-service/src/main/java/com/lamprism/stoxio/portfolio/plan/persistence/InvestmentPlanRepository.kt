package com.lamprism.stoxio.portfolio.plan.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanStatus
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import jakarta.persistence.PersistenceContext
import jakarta.persistence.criteria.Predicate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Access to investment plan configuration records.
 *
 * @author RollW
 */
@Repository
class InvestmentPlanRepository(
    private val investmentPlanDao: InvestmentPlanDao,
) : CommonRepository<InvestmentPlanEntity, Long>(investmentPlanDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    fun findByResourceId(resourceId: String): InvestmentPlanEntity? {
        return findOne { root, _, cb ->
            cb.equal(root.get(InvestmentPlanEntity_.resourceId), resourceId)
        }.orElse(null)
    }

    fun findByResourceIdAndUserId(resourceId: String, userId: Long): InvestmentPlanEntity? {
        return findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(InvestmentPlanEntity_.resourceId), resourceId),
                cb.equal(root.get(InvestmentPlanEntity_.userId), userId),
            )
        }.orElse(null)
    }

    fun findByResourceIdForUpdate(resourceId: String): InvestmentPlanEntity? {
        val entity = findByResourceId(resourceId) ?: return null
        val id = entity.id ?: return null
        return entityManager.find(InvestmentPlanEntity::class.java, id, LockModeType.PESSIMISTIC_WRITE)
    }

    fun findForUser(userId: Long, instrumentId: InstrumentId?, limit: Int): List<InvestmentPlanEntity> {
        return findAll(
            { root, _, cb ->
                val predicates = mutableListOf<Predicate>()
                predicates.add(cb.equal(root.get(InvestmentPlanEntity_.userId), userId))
                if (instrumentId != null) {
                    predicates.add(
                        cb.equal(root.get(InvestmentPlanEntity_.instrumentId), instrumentId.canonical),
                    )
                }
                cb.and(*predicates.toTypedArray())
            },
            PageRequest.of(0, limit.coerceIn(MIN_LIMIT, MAX_LIMIT), USER_SORT),
        ).content
    }

    fun findByStatusAfter(
        status: InvestmentPlanStatus,
        afterResourceId: String?,
        limit: Int,
    ): List<InvestmentPlanEntity> {
        return findAll(
            { root, _, cb ->
                val predicates = mutableListOf<Predicate>()
                predicates.add(cb.equal(root.get(InvestmentPlanEntity_.status), status))
                afterResourceId?.let {
                    predicates.add(cb.greaterThan(root.get(InvestmentPlanEntity_.resourceId), it))
                }
                cb.and(*predicates.toTypedArray())
            },
            PageRequest.of(0, limit.coerceIn(MIN_LIMIT, MAX_LIMIT), RESOURCE_SORT),
        ).content
    }

    companion object {
        private const val MIN_LIMIT = 1
        private const val MAX_LIMIT = 500
        private val USER_SORT = Sort.by(Sort.Direction.DESC, InvestmentPlanEntity_.UPDATED_AT)
        private val RESOURCE_SORT = Sort.by(Sort.Direction.ASC, InvestmentPlanEntity_.RESOURCE_ID)
    }
}
