package com.lamprism.stoxio.portfolio.plan.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanExecutionStatus
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import jakarta.persistence.PersistenceContext
import jakarta.persistence.criteria.Predicate
import java.math.BigDecimal
import java.time.Instant
import java.util.HashMap
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Access to materialized investment plan executions.
 *
 * @author RollW
 */
@Repository
class InvestmentPlanExecutionRepository(
    private val investmentPlanExecutionDao: InvestmentPlanExecutionDao,
) : CommonRepository<InvestmentPlanExecutionEntity, Long>(investmentPlanExecutionDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    fun findByResourceId(resourceId: String): InvestmentPlanExecutionEntity? {
        return findOne { root, _, cb ->
            cb.equal(root.get(InvestmentPlanExecutionEntity_.resourceId), resourceId)
        }.orElse(null)
    }

    fun findByResourceIdForUpdate(resourceId: String): InvestmentPlanExecutionEntity? {
        val entity = findByResourceId(resourceId) ?: return null
        val id = entity.id ?: return null
        return entityManager.find(InvestmentPlanExecutionEntity::class.java, id, LockModeType.PESSIMISTIC_WRITE)
    }

    fun findLatestByPlanResourceId(planResourceId: String): InvestmentPlanExecutionEntity? {
        return findAll(
            { root, _, cb ->
                cb.equal(root.get(InvestmentPlanExecutionEntity_.planResourceId), planResourceId)
            },
            PageRequest.of(0, 1, LATEST_SORT),
        ).content.firstOrNull()
    }

    fun findByPlanResourceId(planResourceId: String, limit: Int): List<InvestmentPlanExecutionEntity> {
        return findAll(
            { root, _, cb ->
                cb.equal(root.get(InvestmentPlanExecutionEntity_.planResourceId), planResourceId)
            },
            PageRequest.of(0, limit.coerceIn(MIN_LIMIT, MAX_LIMIT), HISTORY_SORT),
        ).content
    }

    fun summarizeByPlanResourceId(planResourceId: String): InvestmentPlanExecutionSummary {
        return summarizeByPlanResourceIds(listOf(planResourceId))[planResourceId]
            ?: InvestmentPlanExecutionSummary.EMPTY
    }

    fun summarizeByPlanResourceIds(planResourceIds: Collection<String>): Map<String, InvestmentPlanExecutionSummary> {
        if (planResourceIds.isEmpty()) {
            return emptyMap()
        }
        val accumulators = HashMap<String, SummaryAccumulator>()
        var pageNumber = 0
        while (true) {
            val page = findAll(
                { root, _, cb ->
                    root.get<String>(InvestmentPlanExecutionEntity_.planResourceId).`in`(planResourceIds)
                },
                PageRequest.of(pageNumber, SUMMARY_PAGE_SIZE, SUMMARY_SORT),
            )
            page.content.forEach { execution ->
                accumulators.getOrPut(execution.planResourceId) { SummaryAccumulator() }
                    .accept(execution)
            }
            if (!page.hasNext()) {
                break
            }
            pageNumber++
        }
        return accumulators.mapValues { (_, accumulator) -> accumulator.toSummary() }
    }

    fun findPendingDue(now: Instant, limit: Int): List<InvestmentPlanExecutionEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(InvestmentPlanExecutionEntity_.status), InvestmentPlanExecutionStatus.PENDING),
                    cb.lessThanOrEqualTo(root.get(InvestmentPlanExecutionEntity_.scheduledAt), now),
                )
            },
            PageRequest.of(0, limit.coerceIn(MIN_LIMIT, MAX_LIMIT), PENDING_SORT),
        ).content
    }

    companion object {
        private const val MIN_LIMIT = 1
        private const val MAX_LIMIT = 500
        private const val SUMMARY_PAGE_SIZE = 500
        private val LATEST_SORT = Sort.by(
            Sort.Direction.DESC,
            InvestmentPlanExecutionEntity_.SCHEDULED_AT,
            InvestmentPlanExecutionEntity_.RESOURCE_ID,
        )
        private val HISTORY_SORT = Sort.by(
            Sort.Direction.DESC,
            InvestmentPlanExecutionEntity_.SCHEDULED_AT,
            InvestmentPlanExecutionEntity_.RESOURCE_ID,
        )
        private val PENDING_SORT = Sort.by(
            Sort.Direction.ASC,
            InvestmentPlanExecutionEntity_.SCHEDULED_AT,
            InvestmentPlanExecutionEntity_.RESOURCE_ID,
        )
        private val SUMMARY_SORT = Sort.by(
            Sort.Direction.ASC,
            InvestmentPlanExecutionEntity_.PLAN_RESOURCE_ID,
            InvestmentPlanExecutionEntity_.SCHEDULED_AT,
            InvestmentPlanExecutionEntity_.RESOURCE_ID,
        )
    }

    private class SummaryAccumulator {
        private var latestScheduledAt: Instant? = null
        private var investedAmount = BigDecimal.ZERO

        fun accept(execution: InvestmentPlanExecutionEntity) {
            if (latestScheduledAt == null || execution.scheduledAt.isAfter(latestScheduledAt)) {
                latestScheduledAt = execution.scheduledAt
            }
            if (execution.status == InvestmentPlanExecutionStatus.CREATED) {
                investedAmount = investedAmount.add(execution.ruleSnapshot.amount.amount)
            }
        }

        fun toSummary(): InvestmentPlanExecutionSummary = InvestmentPlanExecutionSummary(
            latestScheduledAt = latestScheduledAt,
            investedAmount = investedAmount,
        )
    }
}
