package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.trade.SettledTradeQuery
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.TradeSide
import java.math.BigDecimal
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Records portfolio events caused by due instrument events.
 *
 * @author RollW
 */
@Service
class InstrumentEventImpactRecorderImpl(
    private val settledTradeQuery: SettledTradeQuery,
    private val portfolioEventLog: PortfolioEventLog,
    private val portfolioEventRecorder: PortfolioEventRecorder,
    private val tradeDateResolver: TradeDateResolver,
) : InstrumentEventImpactRecorder {
    override fun recordImpacts(source: InstrumentEvent) {
        val tradesByUser = settledTradeQuery.byInstrument(source.instrumentId).groupBy { it.userId }
        for ((userId, trades) in tradesByUser) {
            val portfolioEvent = portfolioEventForUser(userId, source, trades) ?: continue
            portfolioEventRecorder.recordFromInstrumentEvent(userId, source, portfolioEvent)
        }
    }

    private fun portfolioEventForUser(
        userId: Long,
        source: InstrumentEvent,
        trades: List<Trade>,
    ): PortfolioEventPayload? {
        val quantity = eligibleQuantityOn(userId, source.instrumentId, source.eligibilityDate, trades)
        if (quantity.signum() <= 0) {
            return null
        }
        if (existsRecordedImpact(source.id, userId)) {
            return null
        }
        return source.payload.portfolioImpacts(quantity).firstOrNull()
    }

    private fun eligibleQuantityOn(
        userId: Long,
        instrumentId: InstrumentId,
        eligibilityDate: LocalDate,
        trades: List<Trade>,
    ): BigDecimal {
        var quantity = BigDecimal.ZERO
        for (trade in trades) {
            quantity = applyTradeQuantity(quantity, instrumentId, eligibilityDate, trade)
        }
        val events = portfolioEventLog.byUserAndInstrumentOnOrBefore(userId, instrumentId, eligibilityDate)
        for (event in events) {
            quantity = quantity.add(event.payload.quantityChange())
        }
        return quantity
    }

    private fun applyTradeQuantity(
        current: BigDecimal,
        instrumentId: InstrumentId,
        eligibilityDate: LocalDate,
        trade: Trade,
    ): BigDecimal {
        val quantity = trade.quantity ?: return current
        val marketDate = tradeDateResolver.resolve(instrumentId, trade.tradedAt)
        if (marketDate.isAfter(eligibilityDate)) {
            return current
        }
        if (trade.side == TradeSide.SELL) {
            return current.subtract(quantity)
        }
        return current.add(quantity)
    }

    private fun existsRecordedImpact(
        sourceInstrumentEventId: String,
        userId: Long,
    ): Boolean {
        return portfolioEventLog.hasSourceImpact(sourceInstrumentEventId, userId)
    }
}
