package com.lamprism.stoxio.agent.tools.portfolio

/**
 * Compact investment plan representation for the advisor.
 *
 * @author RollW
 */
data class InvestmentPlanBrief(
    val id: String,
    val instrumentId: String,
    val instrumentName: String,
    val amount: String,
    val frequency: String,
    val schedule: String,
    val executionTime: String,
    val status: String,
    val startDate: String,
    val endDate: String?,
    val nextExecutionAt: String?,
    val investedAmount: String,
)
