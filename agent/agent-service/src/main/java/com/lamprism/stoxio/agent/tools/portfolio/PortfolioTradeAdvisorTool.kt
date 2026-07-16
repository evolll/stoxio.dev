package com.lamprism.stoxio.agent.tools.portfolio

import com.lamprism.stoxio.agent.history.ConversationUserResolver
import com.lamprism.stoxio.agent.tools.AdvisorTool
import com.lamprism.stoxio.agent.tools.ToolArguments
import com.lamprism.stoxio.agent.tools.ToolResultText
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeProvider
import com.lamprism.stoxio.portfolio.trade.TradeSide
import com.lamprism.stoxio.portfolio.trade.TradeStatus
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.agent.tool.ToolMemoryId
import java.math.BigDecimal
import java.time.OffsetDateTime
import org.springframework.stereotype.Component

/**
 * Interactive-only portfolio mutation tools.
 *
 * @author RollW
 */
@Component
class PortfolioTradeAdvisorTool(
    private val tradeProvider: TradeProvider,
    private val conversationUserResolver: ConversationUserResolver,
) : AdvisorTool {

    @Tool(
        name = "portfolio_record_trade",
        value = [
            "Record an investment entry for the current user. Positive amount means buy, negative amount means sell. The system resolves the unit price and computes the share count.",
        ],
    )
    fun recordTrade(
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
            name = "tradedAt",
            description = "Exact trade time in yyyy-MM-dd HH:mm:ss or ISO offset date-time format. Date-only values are rejected.",
        ) tradedAt: String,
    ): String {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolResultText.failure("Cannot resolve the current user for this conversation.")
        if (amount == 0.0) {
            return ToolResultText.failure("amount must not be zero.")
        }
        val id = runCatching { InstrumentId.parse(instrumentId) }.getOrElse {
            return ToolResultText.failure("Invalid instrument id '$instrumentId'.")
        }
        val instant = ToolArguments.requireTradeDateTime(tradedAt, id)
            ?: return ToolResultText.failure(
                "Invalid tradedAt '$tradedAt'. Expected ${ToolArguments.tradeDateTimeFormat()} or an ISO offset date-time. Ask the user for the exact trade time before recording.",
            )

        return try {
            val trade = tradeProvider.place(
                userId = userId,
                instrumentId = id,
                amount = Money.of(BigDecimal.valueOf(amount), currencyOf(id, currency)),
                tradedAt = instant,
            )
            val direction = if (amount > 0) "Bought" else "Sold"
            val qty = trade.quantity ?: BigDecimal.ZERO
            PortfolioToolResultRenderer.renderTrade(
                TradeResult(
                    tradeId = trade.id,
                    instrumentId = trade.instrumentId.canonical,
                    quantity = qty,
                    status = trade.status.name,
                    message = "$direction ${qty.abs()} shares of $instrumentId.",
                ),
            )
        } catch (e: StoxioException) {
            ToolResultText.failure(e.message ?: "Trade failed. Check the instrument id and amount.")
        }
    }

    @Tool(
        name = "portfolio_list_trades",
        value = [
            "List the current user's investment records with optional filters for instrument id, direction, status, time range, and result limit.",
        ],
    )
    fun listTrades(
        @ToolMemoryId conversationId: String,
        @P(
            name = "instrumentId",
            description = "Optional canonical instrument id filter, e.g. 'STOCK.CN.600519'. Leave empty for all instruments.",
        ) instrumentId: String?,
        @P(
            name = "direction",
            description = "Optional direction filter: BUY or SELL. Leave empty for both.",
        ) direction: String?,
        @P(
            name = "status",
            description = "Optional status filter: PENDING_PRICE, PENDING_FX, SETTLED, or CANCELLED. Leave empty for all statuses.",
        ) status: String?,
        @P(
            name = "startTime",
            description = "Optional inclusive start trade time in yyyy-MM-dd or ISO date-time format.",
        ) startTime: String?,
        @P(
            name = "endTime",
            description = "Optional inclusive end trade time in yyyy-MM-dd or ISO date-time format.",
        ) endTime: String?,
        @P(
            name = "limit",
            description = "Maximum number of records to return, between 1 and 100.",
        ) limit: Int?,
    ): String {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolResultText.failure("Cannot resolve the current user for this conversation.")
        val idFilter = parseInstrumentFilter(instrumentId)
        if (!instrumentId.isNullOrBlank() && idFilter == null) {
            return ToolResultText.failure(
                "Invalid instrumentId '$instrumentId'. Expected format: TYPE.REGION.code.",
            )
        }
        val sideFilter = parseSide(direction)
        if (!direction.isNullOrBlank() && sideFilter == null) {
            return ToolResultText.failure("Invalid direction '$direction'. Use BUY or SELL.")
        }
        val statusFilter = parseStatus(status)
        if (!status.isNullOrBlank() && statusFilter == null) {
            return ToolResultText.failure(
                "Invalid status '$status'. Use PENDING_PRICE, PENDING_FX, SETTLED, or CANCELLED.",
            )
        }
        val start = parseOptionalTime(startTime)
        if (!startTime.isNullOrBlank() && start == null) {
            return ToolResultText.failure(
                "Invalid startTime '$startTime'. Expected ${ToolArguments.dateFormat()} or an ISO date-time.",
            )
        }
        val end = parseOptionalTime(endTime)
        if (!endTime.isNullOrBlank() && end == null) {
            return ToolResultText.failure(
                "Invalid endTime '$endTime'. Expected ${ToolArguments.dateFormat()} or an ISO date-time.",
            )
        }
        val max = ToolArguments.coerceLimit(limit ?: DEFAULT_LIMIT, MAX_LIMIT)
        val trades = tradeProvider.list(
            userId = userId,
            instrumentId = idFilter,
            side = sideFilter,
            status = statusFilter,
            startTime = start,
            endTime = end,
            limit = max,
        ).map { toBrief(it) }
        return PortfolioToolResultRenderer.renderTrades(trades)
    }

    private fun currencyOf(id: InstrumentId, currency: String?): String {
        return currency?.takeIf { it.isNotBlank() } ?: InstrumentCurrency.of(id.type, id.region)
    }

    private fun parseInstrumentFilter(instrumentId: String?): InstrumentId? {
        if (instrumentId.isNullOrBlank()) {
            return NO_INSTRUMENT_FILTER
        }
        return runCatching { InstrumentId.parse(instrumentId) }.getOrNull()
    }

    private fun parseSide(direction: String?): TradeSide? {
        if (direction.isNullOrBlank()) {
            return NO_SIDE_FILTER
        }
        return runCatching { TradeSide.valueOf(direction.trim().uppercase()) }.getOrNull()
    }

    private fun parseStatus(status: String?): TradeStatus? {
        if (status.isNullOrBlank()) {
            return NO_STATUS_FILTER
        }
        return runCatching { TradeStatus.valueOf(status.trim().uppercase()) }.getOrNull()
    }

    private fun parseOptionalTime(value: String?): OffsetDateTime? {
        if (value.isNullOrBlank()) {
            return NO_TIME_FILTER
        }
        return ToolArguments.requireInstant(value)
    }

    private fun toBrief(trade: Trade): TradeBrief {
        return TradeBrief(
            id = trade.id,
            instrumentId = trade.instrumentId.canonical,
            direction = trade.side.name,
            status = trade.status.name,
            amount = trade.amount.toCompactString(),
            quantity = trade.quantity,
            price = trade.price?.toCompactString(),
            priceSource = trade.priceSource?.name,
            tradedAt = trade.tradedAt.toString(),
        )
    }

    companion object {
        private const val DEFAULT_LIMIT = 20
        private const val MAX_LIMIT = 100
        private val NO_INSTRUMENT_FILTER: InstrumentId? = null
        private val NO_SIDE_FILTER: TradeSide? = null
        private val NO_STATUS_FILTER: TradeStatus? = null
        private val NO_TIME_FILTER: OffsetDateTime? = null
    }
}
