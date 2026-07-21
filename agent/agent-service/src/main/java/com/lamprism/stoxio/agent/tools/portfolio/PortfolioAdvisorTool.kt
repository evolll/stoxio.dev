package com.lamprism.stoxio.agent.tools.portfolio

import com.lamprism.stoxio.agent.history.ConversationUserResolver
import com.lamprism.stoxio.agent.tools.AdvisorTool
import com.lamprism.stoxio.agent.tools.ToolResultText
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
import com.lamprism.stoxio.portfolio.analysis.PortfolioAnalyzer
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioRiskAnalyzer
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
    private val riskAnalyzer: PortfolioRiskAnalyzer,
    private val instrumentRegistry: InstrumentRegistry,
    private val userPreferenceProvider: UserPreferenceProvider,
    private val conversationUserResolver: ConversationUserResolver,
) : AdvisorTool {

    @Tool(
        name = "portfolio_list_holdings",
        value = [
            "List the current user's holdings with live profit and loss. Returns instrument id, name, quantity, cost price, current price, daily change percent, and profit-loss percent per position. pricingStatus tells whether quote-derived zero values are real or placeholders.",
        ],
    )
    fun listHoldings(@ToolMemoryId conversationId: String): String {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolResultText.failure("Cannot resolve the current user for this conversation.")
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
        return PortfolioToolResultRenderer.renderHoldings(holdings)
    }

    @Tool(
        name = "portfolio_get_summary",
        value = [
            "Get the current user's total portfolio market value, today profit-loss, and total profit-loss in currency units.",
        ],
    )
    fun getSummary(@ToolMemoryId conversationId: String): String {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolResultText.failure("Cannot resolve the current user for this conversation.")
        val summary = analyzer.summary(userId, displayCurrencyOf(userId))
        return PortfolioToolResultRenderer.renderSummary(
            PortfolioSummary(
                totalValue = summary.totalValue.toCompactString(),
                todayProfitLoss = summary.today.profitLoss.toCompactString(),
                totalProfitLoss = summary.total.profitLoss.toCompactString(),
            ),
        )
    }

    @Tool(
        name = "portfolio_get_risk_analysis",
        value = [
            "Get cash-flow-correct portfolio risk metrics using up to 252 effective historical days: annualized volatility, maximum drawdown, Sharpe ratio with an explicit risk-free-rate status, weighted concentration, volatility and drawdown contributors, and pairwise correlations. Results explicitly report insufficient history or excluded facts caused by missing historical FX rates.",
        ],
    )
    fun getRiskAnalysis(@ToolMemoryId conversationId: String): String {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolResultText.failure("Cannot resolve the current user for this conversation.")
        val snapshot = riskAnalyzer.analyze(userId, displayCurrencyOf(userId))
        val instrumentIds = buildSet {
            snapshot.contributors.forEach { add(it.instrumentId) }
            snapshot.correlations.forEach {
                add(it.firstInstrumentId)
                add(it.secondInstrumentId)
            }
        }
        val instrumentNames = instrumentIds.mapNotNull { canonical ->
            val id = runCatching { InstrumentId.parse(canonical) }.getOrNull() ?: return@mapNotNull null
            val name = instrumentRegistry.register(id)?.name?.takeIf {
                it.isNotBlank() && it != id.canonical && it != id.code
            } ?: return@mapNotNull null
            canonical to name
        }.toMap()
        return PortfolioToolResultRenderer.renderRisk(snapshot, instrumentNames)
    }

    private fun round2(value: Double): Double = round(value * 100.0) / 100.0

    private fun displayCurrencyOf(userId: Long): String =
        userPreferenceProvider.get(userId, "currency", "CNY") ?: "CNY"
}
