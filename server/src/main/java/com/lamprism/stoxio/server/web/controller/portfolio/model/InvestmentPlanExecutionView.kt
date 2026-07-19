package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.portfolio.plan.InvestmentPlanExecution
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanFailureDetails
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanRuleSnapshot
import java.time.Instant

/**
 * REST view of one investment plan execution.
 *
 * @author RollW
 */
data class InvestmentPlanExecutionView(
    val id: String,
    val planId: String,
    val scheduledAt: Instant,
    val status: String,
    val ruleSnapshot: InvestmentPlanRuleSnapshot,
    val tradeId: String?,
    val failureReason: String?,
    val failureDetails: InvestmentPlanFailureDetails?,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        fun from(execution: InvestmentPlanExecution): InvestmentPlanExecutionView {
            return InvestmentPlanExecutionView(
                id = execution.id,
                planId = execution.planId,
                scheduledAt = execution.scheduledAt,
                status = execution.status.name,
                ruleSnapshot = execution.ruleSnapshot,
                tradeId = execution.tradeId,
                failureReason = execution.failureReason?.name,
                failureDetails = execution.failureDetails,
                createdAt = execution.createdAt,
                updatedAt = execution.updatedAt,
            )
        }
    }
}
