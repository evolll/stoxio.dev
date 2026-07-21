package com.lamprism.stoxio.agent.tools.portfolio

import com.lamprism.stoxio.agent.history.ConversationUserResolver
import com.lamprism.stoxio.agent.tools.AdvisorTool
import com.lamprism.stoxio.agent.tools.ToolArguments
import com.lamprism.stoxio.agent.tools.ToolResultText
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
import com.lamprism.stoxio.portfolio.plan.InvestmentPlan
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanExecution
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanProvider
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.agent.tool.ToolMemoryId
import org.springframework.stereotype.Component

/**
 * Read-only investment plan tools.
 *
 * @author RollW
 */
@Component
class InvestmentPlanAdvisorTool(
    private val investmentPlanProvider: InvestmentPlanProvider,
    private val instrumentRegistry: InstrumentRegistry,
    private val conversationUserResolver: ConversationUserResolver,
) : AdvisorTool {

    @Tool(
        name = "portfolio_list_plans",
        value = [
            "List the current user's recurring investment plans with their instrument, amount, schedule, lifecycle status, next execution time, and invested amount. Use only when the user explicitly asks about investment plans.",
        ],
    )
    fun listPlans(@ToolMemoryId conversationId: String): String {
        val userId = resolveUser(conversationId) ?: return unresolvedUser()
        return try {
            investmentPlanProvider.list(userId)
                .map(::toBrief)
                .let(InvestmentPlanToolResultRenderer::renderPlans)
        } catch (cause: StoxioException) {
            ToolResultText.failure(cause.message ?: "Investment plans are unavailable.")
        }
    }

    @Tool(
        name = "portfolio_list_plan_executions",
        value = [
            "List the current user's execution history for one recurring investment plan. Use only when the user explicitly asks about the plan's execution history. Include the plan ID and a modest limit.",
        ],
    )
    fun listPlanExecutions(
        @ToolMemoryId conversationId: String,
        @P(name = "planId", description = "Investment plan resource id.") planId: String,
        @P(name = "limit", description = "Maximum execution records to return, between 1 and 100.") limit: Int?,
    ): String {
        val userId = resolveUser(conversationId) ?: return unresolvedUser()
        if (planId.isBlank()) {
            return ToolResultText.failure("planId is required.")
        }
        val normalizedLimit = ToolArguments.coerceLimit(limit ?: DEFAULT_LIMIT, MAX_LIMIT)
        return try {
            investmentPlanProvider.listExecutions(userId, planId.trim(), normalizedLimit)
                .map(::toBrief)
                .let { InvestmentPlanToolResultRenderer.renderExecutions(planId.trim(), it) }
        } catch (cause: StoxioException) {
            ToolResultText.failure(cause.message ?: "Investment plan executions are unavailable.")
        }
    }

    private fun resolveUser(conversationId: String): Long? =
        conversationUserResolver.resolveUserId(conversationId)

    private fun unresolvedUser(): String =
        ToolResultText.failure("Cannot resolve the current user for this conversation.")

    private fun toBrief(plan: InvestmentPlan): InvestmentPlanBrief {
        return InvestmentPlanBrief(
            id = plan.id,
            instrumentId = plan.instrumentId.canonical,
            instrumentName = instrumentRegistry.register(plan.instrumentId)?.name
                ?.takeIf {
                    it.isNotBlank() && it != plan.instrumentId.canonical && it != plan.instrumentId.code
                }
                ?: plan.instrumentId.code,
            amount = plan.amount.toCompactString(),
            frequency = plan.frequency.name,
            schedule = scheduleOf(plan),
            executionTime = plan.executionTime.toString(),
            status = plan.status.name,
            startDate = plan.startDate.toString(),
            endDate = plan.endDate?.toString(),
            nextExecutionAt = plan.nextExecutionAt?.toString(),
            investedAmount = plan.investedAmount.toCompactString(),
        )
    }

    private fun toBrief(execution: InvestmentPlanExecution): InvestmentPlanExecutionBrief {
        return InvestmentPlanExecutionBrief(
            id = execution.id,
            scheduledAt = execution.scheduledAt.toString(),
            amount = execution.ruleSnapshot.amount.toCompactString(),
            status = execution.status.name,
            tradeId = execution.tradeId,
            failureReason = execution.failureReason?.name,
        )
    }

    private fun scheduleOf(plan: InvestmentPlan): String {
        return when (plan.frequency.name) {
            "WEEKLY" -> "WEEKLY ${plan.weekday ?: "?"}"
            "MONTHLY" -> "MONTHLY ${plan.dayOfMonth ?: "?"}"
            else -> plan.frequency.name
        }
    }

    companion object {
        private const val DEFAULT_LIMIT = 20
        private const val MAX_LIMIT = 100
    }
}
