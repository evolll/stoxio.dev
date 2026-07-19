package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanEntity
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanExecutionEntity
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanExecutionRepository
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanRepository
import java.time.Instant
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

/**
 * Materializes only due occurrences for an active plan.
 *
 * @author RollW
 */
@Component
class InvestmentPlanCycleMaterializer(
    private val planRepository: InvestmentPlanRepository,
    private val executionRepository: InvestmentPlanExecutionRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val scheduleCalculator: InvestmentPlanScheduleCalculator,
    private val transactionTemplate: TransactionTemplate,
) {
    fun materialize(plan: InvestmentPlanEntity, now: Instant, limit: Int): MaterializationResult {
        return transactionTemplate.execute {
            val lockedPlan = planRepository.findByResourceIdForUpdate(plan.resourceId)
                ?: return@execute MaterializationResult(0, true)
            materializeInTransaction(lockedPlan, now, limit)
        }
    }

    fun materializeInTransaction(
        plan: InvestmentPlanEntity,
        now: Instant,
        limit: Int,
    ): MaterializationResult {
        if (plan.status != InvestmentPlanStatus.ACTIVE || limit <= 0) {
            return MaterializationResult(0, true)
        }
        val rule = plan.toRuleSnapshot()
        val latestScheduledAt = executionRepository.findLatestByPlanResourceId(plan.resourceId)?.scheduledAt
        val occurrences = scheduleCalculator.dueOccurrences(
            rule = rule,
            activeFromAt = plan.updatedAt,
            lastScheduledAt = latestScheduledAt,
            now = now,
            limit = limit,
        )
        var created = 0
        for (scheduledAt in occurrences) {
            executionRepository.save(
                InvestmentPlanExecutionEntity().apply {
                    resourceId = identifierGenerator.nextId()
                    planResourceId = plan.resourceId
                    this.scheduledAt = scheduledAt
                    status = InvestmentPlanExecutionStatus.PENDING
                    ruleSnapshot = rule
                },
            )
            created++
        }
        return MaterializationResult(created, occurrences.size < limit)
    }

    fun materializeUntilCaughtUpInTransaction(plan: InvestmentPlanEntity, now: Instant) {
        var result: MaterializationResult
        do {
            result = materializeInTransaction(plan, now, BATCH_SIZE)
        } while (!result.exhausted && result.created > 0)
    }

    data class MaterializationResult(
        val created: Int,
        val exhausted: Boolean,
    )

    companion object {
        private const val BATCH_SIZE = 100
    }
}
