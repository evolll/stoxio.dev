package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventRepository
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.TradeSide
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Records portfolio events caused by due instrument events.
 *
 * @author RollW
 */
@Service
class InstrumentEventImpactRecorderImpl(
    private val tradeRepository: TradeRepository,
    private val portfolioEventRepository: PortfolioEventRepository,
    private val portfolioEventRecorder: PortfolioEventRecorder,
    private val tradeDateResolver: TradeDateResolver,
) : InstrumentEventImpactRecorder {
    override fun recordImpacts(source: InstrumentEvent) {
        val tradesByUser = tradeRepository.findSettledByInstrument(source.instrumentId)
            .map { it.toTrade() }
            .groupBy { it.userId }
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
        return payloadFor(source.payload, quantity)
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
        val events = portfolioEventRepository.findByUserAndInstrumentOnOrBefore(userId, instrumentId, eligibilityDate)
            .map { it.toPortfolioEvent() }
        for (event in events) {
            quantity = applyPortfolioEventQuantity(quantity, event.payload)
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

    private fun applyPortfolioEventQuantity(current: BigDecimal, payload: PortfolioEventPayload): BigDecimal {
        if (payload is QuantityAdjustmentPayload) {
            return current.add(payload.quantityDelta)
        }
        if (payload is CorrectionPayload && payload.quantityDelta != null) {
            return current.add(payload.quantityDelta)
        }
        return current
    }

    private fun payloadFor(payload: InstrumentEventPayload, quantity: BigDecimal): PortfolioEventPayload? {
        if (payload is CashDividendPayload) {
            return cashAdjustment(payload.cash, quantity)
        }
        if (payload is SplitPayload) {
            return quantityAdjustment(payload, quantity)
        }
        if (payload is InstrumentCorrectionPayload) {
            return correction(payload, quantity)
        }
        return null
    }

    private fun cashAdjustment(cashPerUnit: Money, quantity: BigDecimal): PortfolioEventPayload? {
        val totalCash = cashPerUnit.times(quantity)
        if (totalCash.isZero()) {
            return null
        }
        return CashAdjustmentPayload(cash = totalCash)
    }

    private fun quantityAdjustment(split: SplitPayload, quantity: BigDecimal): PortfolioEventPayload? {
        val quantityDelta = splitQuantityDelta(split, quantity)
        if (quantityDelta.signum() == 0) {
            return null
        }
        return QuantityAdjustmentPayload(quantityDelta = quantityDelta)
    }

    private fun correction(correction: InstrumentCorrectionPayload, quantity: BigDecimal): PortfolioEventPayload? {
        val cash = correction.cash?.times(quantity)?.takeUnless { it.isZero() }
        val quantityDelta = correction.split?.let { splitQuantityDelta(it, quantity) }
            ?.takeUnless { it.signum() == 0 }
        if (cash == null && quantityDelta == null) {
            return null
        }
        return CorrectionPayload(cash = cash, quantityDelta = quantityDelta)
    }

    private fun splitQuantityDelta(split: SplitPayload, quantity: BigDecimal): BigDecimal {
        val factor = split.numerator.divide(split.denominator, CALC_SCALE, RoundingMode.HALF_UP)
        return quantity.multiply(factor.subtract(BigDecimal.ONE))
    }

    private fun existsRecordedImpact(
        sourceInstrumentEventId: String,
        userId: Long,
    ): Boolean {
        return portfolioEventRepository.existsBySourceInstrumentEventAndUser(sourceInstrumentEventId, userId)
    }

    companion object {
        private const val CALC_SCALE = 10
    }
}
