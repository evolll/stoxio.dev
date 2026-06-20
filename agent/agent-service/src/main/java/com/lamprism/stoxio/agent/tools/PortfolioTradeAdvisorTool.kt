package com.lamprism.stoxio.agent.tools

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.HoldingProvider
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.service.MemoryId
import java.math.BigDecimal
import org.springframework.stereotype.Component

/**
 * Interactive-only portfolio mutation tools.
 *
 * @author RollW
 */
@Component
class PortfolioTradeAdvisorTool(
    private val holdingProvider: HoldingProvider,
) : AdvisorTool {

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
            ?: return ToolCallResult.fail(
                "Invalid trade time '$tradeTime'. Expected ${ToolArguments.dateFormat()} or an ISO date-time.",
            )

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
}
