package com.lamprism.stoxio.portfolio.plan

import java.time.Instant

/**
 * One materialized occurrence and its associated trade creation result.
 *
 * @author RollW
 */
data class InvestmentPlanExecution(
    val id: String,
    val planId: String,
    val scheduledAt: Instant,
    val status: InvestmentPlanExecutionStatus,
    val ruleSnapshot: InvestmentPlanRuleSnapshot,
    val tradeId: String?,
    val failureReason: InvestmentPlanFailureReason?,
    val failureDetails: InvestmentPlanFailureDetails?,
    val createdAt: Instant,
    val updatedAt: Instant,
)
