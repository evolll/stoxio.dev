package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanRepository
import java.time.LocalDate
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

/**
 * Performs short, database-only lifecycle transitions for investment plans.
 *
 * @author RollW
 */
@Component
class InvestmentPlanLifecycleWriter(
    private val planRepository: InvestmentPlanRepository,
    private val transactionTemplate: TransactionTemplate,
) {

    fun completeIfExpired(planId: String, today: LocalDate): Boolean {
        return transactionTemplate.execute {
            val plan = planRepository.findByResourceIdForUpdate(planId) ?: return@execute false
            val endDate = plan.endDate ?: return@execute false
            if (plan.status != InvestmentPlanStatus.ACTIVE || !today.isAfter(endDate)) {
                return@execute false
            }
            plan.status = InvestmentPlanStatus.COMPLETED
            planRepository.save(plan)
            true
        }
    }
}
