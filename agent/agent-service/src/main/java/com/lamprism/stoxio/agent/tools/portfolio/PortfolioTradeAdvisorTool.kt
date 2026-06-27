package com.lamprism.stoxio.agent.tools.portfolio

import com.lamprism.stoxio.agent.history.ConversationUserResolver
import com.lamprism.stoxio.agent.tools.AdvisorTool
import com.lamprism.stoxio.agent.tools.ToolArguments
import com.lamprism.stoxio.agent.tools.ToolCallResult
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentCurrency
import com.lamprism.stoxio.portfolio.holding.HoldingProvider
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.agent.tool.ToolMemoryId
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
    private val conversationUserResolver: ConversationUserResolver,
) : AdvisorTool {

    @Tool("Record a trade for the current user. Positive amount = buy, negative = sell. The system resolves the unit price and computes the share count. Sell consumes lots in FIFO order.")
    fun trade(
        @ToolMemoryId conversationId: String,
        @P(
            name = "instrumentId",
            description = "Instrument canonical id, e.g. 'STOCK.CN.600519' or 'STOCK.US.AAPL'",
        ) instrumentId: String,
        @P(
            name = "amount",
            description = "Signed money amount. Positive = buy, negative = sell.",
        ) amount: Double,
        @P(
            name = "currency",
            description = "Currency code for the signed money amount, e.g. CNY, USD, HKD. Leave empty to use the instrument's native currency.",
        ) currency: String?,
        @P(
            name = "tradeTime",
            description = "Trade time in yyyy-MM-dd format, optionally with time HH:mm:ss"
        ) tradeTime: String,
    ): ToolCallResult<TradeResult> {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolCallResult.fail("Cannot resolve the current user for this conversation.")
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
                Money.of(BigDecimal.valueOf(amount), currencyOf(id, currency)),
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

    private fun currencyOf(id: InstrumentId, currency: String?): String {
        return currency?.takeIf { it.isNotBlank() } ?: InstrumentCurrency.of(id.type, id.region)
    }
}
