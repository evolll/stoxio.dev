package com.lamprism.stoxio.agent.tools.portfolio

import com.lamprism.stoxio.agent.history.ConversationUserResolver
import com.lamprism.stoxio.agent.tools.AdvisorTool
import com.lamprism.stoxio.agent.tools.ToolCallResult
import com.lamprism.stoxio.portfolio.analysis.PortfolioAnalyzer
import com.lamprism.stoxio.user.UserPreferenceProvider
import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.agent.tool.ToolMemoryId
import kotlin.math.round
import org.springframework.stereotype.Component

/**
 * @author RollW
 */
@Component
class PortfolioAdvisorTool(
    private val analyzer: PortfolioAnalyzer,
    private val userPreferenceProvider: UserPreferenceProvider,
    private val conversationUserResolver: ConversationUserResolver,
) : AdvisorTool {

    @Tool(
        name = "portfolio_list_holdings",
        value = [
            "List the current user's holdings with live profit and loss. Returns instrument id, name, quantity, cost price, current price, daily change percent, and profit-loss percent per position. pricingStatus tells whether quote-derived zero values are real or placeholders.",
        ],
    )
    fun listHoldings(@ToolMemoryId conversationId: String): ToolCallResult<List<HoldingBrief>> {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolCallResult.fail("Cannot resolve the current user for this conversation.")
        val holdings = analyzer.positions(userId, displayCurrencyOf(userId)).map {
            HoldingBrief(
                instrumentId = it.instrumentId.canonical,
                name = it.name,
                quantity = it.quantity.toDouble(),
                costPrice = it.costPrice.toCompactString(),
                pricingStatus = it.pricingStatus,
                currentPrice = it.lastPrice.toCompactString(),
                changePercent = round2(it.today.percent),
                profitLossPercent = round2(it.total.percent),
            )
        }
        return ToolCallResult.ok(holdings)
    }

    @Tool(
        name = "portfolio_get_summary",
        value = [
            "Get the current user's total portfolio market value, today profit-loss, and total profit-loss in currency units.",
        ],
    )
    fun getSummary(@ToolMemoryId conversationId: String): ToolCallResult<PortfolioSummary> {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolCallResult.fail("Cannot resolve the current user for this conversation.")
        val summary = analyzer.summary(userId, displayCurrencyOf(userId))
        return ToolCallResult.ok(
            PortfolioSummary(
                totalValue = summary.totalValue.toCompactString(),
                todayProfitLoss = summary.today.profitLoss.toCompactString(),
                totalProfitLoss = summary.total.profitLoss.toCompactString(),
            ),
        )
    }

    private fun round2(value: Double): Double = round(value * 100.0) / 100.0

    private fun displayCurrencyOf(userId: Long): String =
        userPreferenceProvider.get(userId, "currency", "CNY") ?: "CNY"
}
