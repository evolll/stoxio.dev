package com.lamprism.stoxio.agent.tools

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.HoldingProvider
import com.lamprism.stoxio.portfolio.PortfolioAnalyzer
import com.lamprism.stoxio.user.UserPreferenceProvider
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.service.MemoryId
import java.math.BigDecimal
import kotlin.math.round
import org.springframework.stereotype.Component

/**
 * @author RollW
 */
@Component
class PortfolioAdvisorTool(
    private val analyzer: PortfolioAnalyzer,
    private val holdingProvider: HoldingProvider,
    private val userPreferenceProvider: UserPreferenceProvider,
) : AdvisorTool {

    @Tool("List the current user's holdings with live profit and loss. Returns instrument id, name, quantity, cost price, current price, daily change percent and profit-loss percent per position.")
    fun getMyHoldings(@MemoryId userId: Long): ToolCallResult<List<HoldingBrief>> {
        val holdings = analyzer.positions(userId, displayCurrencyOf(userId)).map {
            HoldingBrief(
                instrumentId = it.instrumentId.canonical,
                name = it.name,
                quantity = it.quantity.toDouble(),
                costPrice = it.costPrice.toCompactString(),
                currentPrice = it.lastPrice.toCompactString(),
                changePercent = round2(it.today.percent),
                profitLossPercent = round2(it.total.percent),
            )
        }
        return ToolCallResult.ok(holdings)
    }

    @Tool("Get the current user's total portfolio market value and total profit-loss in currency units.")
    fun getPortfolioSummary(@MemoryId userId: Long): ToolCallResult<PortfolioSummary> {
        val summary = analyzer.summary(userId, displayCurrencyOf(userId))
        return ToolCallResult.ok(
            PortfolioSummary(
                totalValue = summary.totalValue.toCompactString(),
                todayProfitLoss = summary.today.profitLoss.toCompactString(),
                totalProfitLoss = summary.total.profitLoss.toCompactString(),
            ),
        )
    }

    @Tool("Record a trade for the current user. Positive amount = buy, negative = sell. The system resolves the unit price and computes the share count. Sell consumes lots in FIFO order.")
    fun trade(
        @MemoryId userId: Long,
        @P("Instrument canonical id, e.g. 'STOCK.CN.600519' or 'STOCK.US.AAPL'") instrumentId: String,
        @P("Signed money amount in the instrument's native currency. Positive = buy, negative = sell.") amount: Double,
        @P("Trade time in yyyy-MM-dd format, optionally with time HH:mm:ss") tradeTime: String,
    ): ToolCallResult<TradeResult> {
        if (amount == 0.0) {
            return ToolCallResult.fail("amount must not be zero.")
        }
        val id = runCatching { InstrumentId.parse(instrumentId) }.getOrElse {
            return ToolCallResult.fail("Invalid instrument id '$instrumentId'.")
        }
        val instant = ToolArguments.requireInstant(tradeTime)
            ?: return ToolCallResult.fail("Invalid trade time '$tradeTime'. Expected ${ToolArguments.dateFormat()} or an ISO date-time.")

        return try {
            val affected = holdingProvider.trade(
                userId,
                id,
                BigDecimal.valueOf(amount),
                instant,
            )
            val first = affected.firstOrNull()
            val direction = if (amount > 0) "Bought" else "Sold"
            val qty = first?.quantity ?: BigDecimal.ZERO
            ToolCallResult.ok(
                TradeResult(
                    instrumentId = first?.instrumentId?.canonical ?: instrumentId,
                    quantity = qty,
                    message = "$direction ${qty.abs()} shares of $instrumentId.",
                ),
            )
        } catch (e: StoxioException) {
            ToolCallResult.fail(e.message ?: "Trade failed. Check the instrument id and amount.")
        }
    }

    private fun round2(value: Double): Double = round(value * 100.0) / 100.0

    private fun displayCurrencyOf(userId: Long): String =
        userPreferenceProvider.get(userId, "currency", "CNY") ?: "CNY"
}
