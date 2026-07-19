package com.lamprism.stoxio.agent.tools.portfolio

/**
 * Compact investment plan execution representation for the advisor.
 *
 * @author RollW
 */
data class InvestmentPlanExecutionBrief(
    val id: String,
    val scheduledAt: String,
    val amount: String,
    val status: String,
    val tradeId: String?,
    val failureReason: String?,
)
