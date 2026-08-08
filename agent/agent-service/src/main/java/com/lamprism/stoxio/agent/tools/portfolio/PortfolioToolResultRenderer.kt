package com.lamprism.stoxio.agent.tools.portfolio

import com.lamprism.stoxio.agent.tools.ToolResultText
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.performance.RiskFreeRateStatus
import com.lamprism.stoxio.portfolio.analysis.PortfolioPositionPricingStatus
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioRiskContributorRole
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioRiskSnapshot
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioRiskStatus

/**
 * Renders portfolio and trade results as concise model-readable text.
 *
 * Example:
 * ```
 * Portfolio summary
 * Total value: CNY120000.00
 * Today's P/L: CNY800.00
 * Total P/L: CNY12000.00
 * ```
 *
 * Position and risk states include semantic descriptions and stable codes:
 * ```
 * 1. Example Corp (STOCK.US.EXAMPLE) | pricing: Latest quote unavailable [QUOTE_UNAVAILABLE]
 * Status: Incomplete because historical FX data is missing [FX_INCOMPLETE]
 * ```
 *
 * Trade results follow the same convention:
 * ```
 * Status: Waiting for FX conversion [PENDING_FX]
 * ```
 *
 * @author RollW
 */
object PortfolioToolResultRenderer {

    fun renderHoldings(holdings: List<HoldingBrief>): String {
        if (holdings.isEmpty()) {
            return "Portfolio holdings: none."
        }
        return buildString {
            append("Portfolio holdings: ")
            append(holdings.size)
            for ((index, holding) in holdings.withIndex()) {
                append("\n")
                append(index + 1)
                append(". ")
                append(ToolResultText.inline(holding.name))
                append(" (")
                append(holding.instrumentId)
                append(") | quantity: ")
                append(ToolResultText.decimal(holding.quantity))
                append(" | cost: ")
                append(holding.costPrice)
                append(" | current: ")
                append(holding.currentPrice)
                append(" | day change: ")
                append(ToolResultText.percent(holding.changePercent))
                append(" | total P/L: ")
                append(ToolResultText.percent(holding.profitLossPercent))
                append(" | pricing: ")
                append(pricingStatusText(holding.pricingStatus))
            }
        }
    }

    fun renderSummary(summary: PortfolioSummary): String = buildString {
        append("Portfolio summary")
        append("\nTotal value: ")
        append(summary.totalValue)
        append("\nToday's P/L: ")
        append(summary.todayProfitLoss)
        append("\nTotal P/L: ")
        append(summary.totalProfitLoss)
    }

    fun renderRisk(snapshot: PortfolioRiskSnapshot, instrumentNames: Map<String, String> = emptyMap()): String =
        buildString {
            append("Portfolio risk analysis")
            append("\nStatus: ")
            append(riskStatusText(snapshot.status))
            append("\nDisplay currency: ")
            append(snapshot.displayCurrency)
            append("\nAs of: ")
            append(snapshot.asOf ?: "unavailable")
            append("\nEffective history: ")
            append(snapshot.effectiveDays)
            append(" days")
            appendPercent("Annualized volatility", snapshot.annualizedVolatilityPercent)
            appendPercent("Maximum drawdown", snapshot.maxDrawdownPercent)
            appendMetric("Sharpe ratio", snapshot.sharpeRatio)
            append("\nRisk-free rate status: ")
            append(riskFreeRateStatusText(snapshot.riskFreeRateStatus))
            if (!snapshot.warning.isNullOrBlank()) {
                append("\nWarning: ")
                append(ToolResultText.inline(snapshot.warning))
            }
            if (snapshot.contributors.isNotEmpty()) {
                append("\nRisk contributors:")
                for (contributor in snapshot.contributors) {
                    append("\n- ")
                    append(instrumentLabel(contributor.instrumentId, instrumentNames))
                    append(" (")
                    append(contributor.instrumentId)
                    append(")")
                    append(" | ")
                    append(contributorRoleText(contributor.role))
                    append(": ")
                    append(ToolResultText.percent(contributor.valuePercent))
                }
            }
            if (snapshot.correlations.isNotEmpty()) {
                append("\nPairwise correlations:")
                for (correlation in snapshot.correlations) {
                    append("\n- ")
                    append(instrumentLabel(correlation.firstInstrumentId, instrumentNames))
                    append(" (")
                    append(correlation.firstInstrumentId)
                    append(") / ")
                    append(instrumentLabel(correlation.secondInstrumentId, instrumentNames))
                    append(" (")
                    append(correlation.secondInstrumentId)
                    append(")")
                    append(": ")
                    append(ToolResultText.decimal(correlation.correlation))
                    append(" over ")
                    append(correlation.commonDays)
                    append(" common days")
                }
            }
        }

    fun renderTrade(result: TradeResult): String = buildString {
        append("Trade recorded")
        append("\nTrade ID: ")
        append(result.tradeId)
        append("\nInstrument: ")
        append(result.instrumentId)
        append("\nQuantity: ")
        append(result.quantity.stripTrailingZeros().toPlainString())
        append("\nStatus: ")
        append(tradeStatusText(result.status))
        append("\nResult: ")
        append(ToolResultText.inline(result.message))
    }

    fun renderTrades(trades: List<TradeBrief>): String {
        if (trades.isEmpty()) {
            return "Trade records: none."
        }
        return buildString {
            append("Trade records: ")
            append(trades.size)
            for ((index, trade) in trades.withIndex()) {
                append("\n")
                append(index + 1)
                append(". ")
                append(trade.tradedAt)
                append(" | ")
                append(tradeDirectionText(trade.direction))
                append(" ")
                append(trade.instrumentId)
                append(" | amount: ")
                append(trade.amount)
                if (trade.quantity != null) {
                    append(" | quantity: ")
                    append(trade.quantity.stripTrailingZeros().toPlainString())
                }
                if (!trade.price.isNullOrBlank()) {
                    append(" | price: ")
                    append(trade.price)
                }
                trade.priceSource?.takeIf { it.isNotBlank() }?.let { priceSource ->
                    append(" (")
                    append(tradePriceSourceText(priceSource))
                    append(")")
                }
                append(" | status: ")
                append(tradeStatusText(trade.status))
                append(" | trade ID: ")
                append(trade.id)
            }
        }
    }

    private fun StringBuilder.appendMetric(label: String, value: Double?) {
        append("\n")
        append(label)
        append(": ")
        append(value?.let(ToolResultText::decimal) ?: "unavailable")
    }

    private fun StringBuilder.appendPercent(label: String, value: Double?) {
        append("\n")
        append(label)
        append(": ")
        append(value?.let(ToolResultText::percent) ?: "unavailable")
    }

    private fun pricingStatusText(status: PortfolioPositionPricingStatus): String = when (status) {
        PortfolioPositionPricingStatus.PRICED -> ToolResultText.semanticCode("Priced", status.name)
        PortfolioPositionPricingStatus.QUOTE_UNAVAILABLE ->
            ToolResultText.semanticCode("Latest quote unavailable", status.name)

        PortfolioPositionPricingStatus.FX_UNAVAILABLE ->
            ToolResultText.semanticCode("FX conversion unavailable", status.name)
    }

    private fun riskStatusText(status: PortfolioRiskStatus): String = when (status) {
        PortfolioRiskStatus.AVAILABLE -> ToolResultText.semanticCode("Available", status.name)
        PortfolioRiskStatus.INSUFFICIENT_HISTORY ->
            ToolResultText.semanticCode("Insufficient portfolio history", status.name)

        PortfolioRiskStatus.FX_INCOMPLETE ->
            ToolResultText.semanticCode("Incomplete because historical FX data is missing", status.name)
    }

    private fun riskFreeRateStatusText(status: RiskFreeRateStatus): String = when (status) {
        RiskFreeRateStatus.PROVIDED -> ToolResultText.semanticCode("Market rate provided", status.name)
        RiskFreeRateStatus.ASSUMED_ZERO -> ToolResultText.semanticCode("Zero rate assumed", status.name)
        RiskFreeRateStatus.UNAVAILABLE -> ToolResultText.semanticCode("Rate unavailable", status.name)
    }

    private fun contributorRoleText(role: PortfolioRiskContributorRole): String = when (role) {
        PortfolioRiskContributorRole.CONCENTRATION -> ToolResultText.semanticCode("Concentration", role.name)
        PortfolioRiskContributorRole.VOLATILITY -> ToolResultText.semanticCode("Volatility", role.name)
        PortfolioRiskContributorRole.DRAWDOWN -> ToolResultText.semanticCode("Drawdown", role.name)
    }

    private fun tradeDirectionText(code: String): String = when (code) {
        "BUY" -> ToolResultText.semanticCode("Buy", code)
        "SELL" -> ToolResultText.semanticCode("Sell", code)
        else -> code
    }

    private fun tradeStatusText(code: String): String = when (code) {
        "PENDING_PRICE" -> ToolResultText.semanticCode("Waiting for market price", code)
        "PENDING_FX" -> ToolResultText.semanticCode("Waiting for FX conversion", code)
        "SETTLED" -> ToolResultText.semanticCode("Settled", code)
        "CANCELLED" -> ToolResultText.semanticCode("Cancelled", code)
        else -> code
    }

    private fun tradePriceSourceText(code: String): String = when (code) {
        "MANUAL" -> ToolResultText.semanticCode("Manually supplied price", code)
        "INTRADAY" -> ToolResultText.semanticCode("Intraday market price", code)
        "MARKET_CLOSE" -> ToolResultText.semanticCode("Market closing price", code)
        "NEXT_REGULAR_SESSION" -> ToolResultText.semanticCode("Next regular-session price", code)
        "FUND_NAV" -> ToolResultText.semanticCode("Fund net asset value", code)
        "ESTIMATED" -> ToolResultText.semanticCode("Estimated price", code)
        else -> code
    }

    private fun instrumentLabel(instrumentId: String, instrumentNames: Map<String, String>): String {
        return instrumentNames[instrumentId]?.takeIf {
            it.isNotBlank() && it != instrumentId
        }
            ?: runCatching { InstrumentId.parse(instrumentId).code }.getOrDefault(instrumentId)
    }
}
