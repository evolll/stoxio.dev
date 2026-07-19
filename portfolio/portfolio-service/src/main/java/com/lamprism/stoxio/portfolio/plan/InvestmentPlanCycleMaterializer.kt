package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanEntity
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanExecutionEntity
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanExecutionRepository
import java.sql.SQLException
import java.time.Instant
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

/**
 * Materializes only due occurrences for an active plan.
 *
 * @author RollW
 */
@Component
class InvestmentPlanCycleMaterializer(
    private val executionRepository: InvestmentPlanExecutionRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val scheduleCalculator: InvestmentPlanScheduleCalculator,
    private val transactionTemplate: TransactionTemplate,
) {
    fun materialize(plan: InvestmentPlanEntity, now: Instant, limit: Int): MaterializationResult {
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
            if (persistExecution(plan.resourceId, scheduledAt, rule)) {
                created++
            }
        }
        return MaterializationResult(created, occurrences.size < limit)
    }

    private fun persistExecution(
        planResourceId: String,
        scheduledAt: Instant,
        rule: InvestmentPlanRuleSnapshot,
    ): Boolean {
        return try {
            transactionTemplate.execute {
                executionRepository.save(
                    InvestmentPlanExecutionEntity().apply {
                        resourceId = identifierGenerator.nextId()
                        this.planResourceId = planResourceId
                        this.scheduledAt = scheduledAt
                        status = InvestmentPlanExecutionStatus.PENDING
                        ruleSnapshot = rule
                    },
                )
                true
            }
        } catch (cause: DataIntegrityViolationException) {
            if (!isUniqueConstraintViolation(cause)) {
                throw cause
            }
            false
        }
    }

    private fun isUniqueConstraintViolation(cause: Throwable): Boolean {
        var current: Throwable? = cause
        while (current != null) {
            if (current is SQLException && current.sqlState == UNIQUE_VIOLATION_SQL_STATE) {
                return true
            }
            current = current.cause
        }
        return false
    }

    fun materializeUntilCaughtUp(plan: InvestmentPlanEntity, now: Instant) {
        var result: MaterializationResult
        do {
            result = materialize(plan, now, BATCH_SIZE)
        } while (!result.exhausted && result.created > 0)
    }

    data class MaterializationResult(
        val created: Int,
        val exhausted: Boolean,
    )

    companion object {
        private const val BATCH_SIZE = 100
        private const val UNIQUE_VIOLATION_SQL_STATE = "23505"
    }
}
