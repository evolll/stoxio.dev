package com.lamprism.stoxio.agent.tools.portfolio

import com.lamprism.stoxio.agent.tools.ToolResultText

/**
 * Renders investment plan data as concise model-readable text.
 *
 * @author RollW
 */
object InvestmentPlanToolResultRenderer {

    fun renderPlans(plans: List<InvestmentPlanBrief>): String {
        if (plans.isEmpty()) {
            return "Investment plans: none."
        }
        return buildString {
            append("Investment plans: ")
            append(plans.size)
            for ((index, plan) in plans.withIndex()) {
                append("\n")
                append(index + 1)
                append(". ")
                append(plan.instrumentName)
                append(" (")
                append(plan.instrumentId)
                append(")")
                append(" | ")
                append(plan.amount)
                append(" per ")
                append(plan.schedule)
                append(" at ")
                append(plan.executionTime)
                append(" | status: ")
                append(statusText(plan.status))
                append(" | next: ")
                append(plan.nextExecutionAt ?: "none")
                append(" | invested: ")
                append(plan.investedAmount)
                append(" | plan ID: ")
                append(plan.id)
            }
        }
    }

    fun renderExecutions(planId: String, executions: List<InvestmentPlanExecutionBrief>): String {
        if (executions.isEmpty()) {
            return "Investment plan executions: none for $planId."
        }
        return buildString {
            append("Investment plan executions for ")
            append(planId)
            append(": ")
            append(executions.size)
            for ((index, execution) in executions.withIndex()) {
                append("\n")
                append(index + 1)
                append(". ")
                append(execution.scheduledAt)
                append(" | ")
                append(execution.amount)
                append(" | status: ")
                append(executionStatusText(execution.status))
                execution.tradeId?.let {
                    append(" | trade: ")
                    append(it)
                }
                execution.failureReason?.let {
                    append(" | failure: ")
                    append(ToolResultText.semanticCode(failureText(it), it))
                }
                append(" | execution ID: ")
                append(execution.id)
            }
        }
    }

    private fun statusText(code: String): String = ToolResultText.semanticCode(
        when (code) {
            "ACTIVE" -> "Active"
            "PAUSED" -> "Paused"
            "CANCELED" -> "Canceled"
            "COMPLETED" -> "Completed"
            else -> code
        },
        code,
    )

    private fun executionStatusText(code: String): String = ToolResultText.semanticCode(
        when (code) {
            "PENDING" -> "Pending"
            "CREATED" -> "Trade created"
            "FAILED" -> "Failed"
            else -> code
        },
        code,
    )

    private fun failureText(code: String): String = when (code) {
        "INVALID_CONFIGURATION" -> "Invalid configuration"
        "UNSUPPORTED_INSTRUMENT" -> "Unsupported instrument"
        "TRADE_RESTRICTED" -> "Trading restricted"
        "INVALID_FEE" -> "Invalid fees"
        "INVALID_TRADE_REQUEST" -> "Invalid trade request"
        "BUSINESS_ERROR" -> "Business error"
        else -> code
    }
}
