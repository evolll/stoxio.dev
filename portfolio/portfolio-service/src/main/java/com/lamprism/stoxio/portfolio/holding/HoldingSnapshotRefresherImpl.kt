package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.portfolio.event.CorrectionPayload
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.event.PortfolioEventPayload
import com.lamprism.stoxio.portfolio.event.QuantityAdjustmentPayload
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventRepository
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingEntity
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingRepository
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.TradeSide
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Rebuilds the current holding snapshot by replaying settled facts in market-date order.
 *
 * @author RollW
 */
@Service
class HoldingSnapshotRefresherImpl(
    private val tradeRepository: TradeRepository,
    private val portfolioEventRepository: PortfolioEventRepository,
    private val holdingRepository: HoldingRepository,
    private val tradeDateResolver: TradeDateResolver,
) : HoldingSnapshotRefresher {

    @Transactional
    override fun refresh(userId: Long, instrumentId: InstrumentId) {
        val trades = tradeRepository.findSettledByUserAndInstrument(userId, instrumentId).map { it.toTrade() }
        val events = portfolioEventRepository.findByUser(userId, instrumentId).map { it.toPortfolioEvent() }
        val snapshot = replay(instrumentId, trades, events)
        saveSnapshot(userId, instrumentId, snapshot)
    }

    private fun replay(
        instrumentId: InstrumentId,
        trades: List<Trade>,
        events: List<PortfolioEvent>,
    ): Snapshot {
        val actions = ArrayList<ReplayAction>()
        trades.mapTo(actions) { trade -> ReplayAction.trade(marketDateOf(instrumentId, trade), trade) }
        events.mapTo(actions) { event -> ReplayAction.event(event.eventDate, event) }
        actions.sortWith(compareBy<ReplayAction> { it.date }.thenBy { it.priority })
        val snapshot = Snapshot(InstrumentCurrency.of(instrumentId.type, instrumentId.region))
        for (action in actions) {
            applyAction(snapshot, action)
        }
        return snapshot
    }

    private fun applyAction(snapshot: Snapshot, action: ReplayAction) {
        val trade = action.trade
        if (trade != null) {
            applyTrade(snapshot, trade)
            return
        }
        val event = action.event ?: return
        applyPortfolioEvent(snapshot, event.payload)
    }

    private fun applyTrade(snapshot: Snapshot, trade: Trade) {
        val quantity = trade.quantity ?: return
        val price = trade.price ?: return
        if (trade.side == TradeSide.SELL) {
            snapshot.quantity = snapshot.quantity.subtract(quantity)
            if (snapshot.quantity.signum() <= 0) {
                snapshot.quantity = BigDecimal.ZERO
                snapshot.costPrice = BigDecimal.ZERO
            }
            return
        }
        val currentCost = snapshot.quantity.multiply(snapshot.costPrice)
        val holdingCost = nativeHoldingCostOf(trade, quantity, price)
        val nextQuantity = snapshot.quantity.add(quantity)
        snapshot.quantity = nextQuantity
        snapshot.costPrice = currentCost.add(holdingCost.amount).divide(nextQuantity, COST_PRICE_SCALE, RoundingMode.HALF_UP)
        snapshot.currency = holdingCost.currency
    }

    private fun nativeHoldingCostOf(trade: Trade, quantity: BigDecimal, price: Money): Money {
        val fxRate = trade.fxRate
        if (fxRate != null) {
            return Money.of(trade.amount.amount.abs().multiply(fxRate), price.currency)
        }
        return Money.of(quantity.multiply(price.amount), price.currency)
    }

    private fun applyPortfolioEvent(snapshot: Snapshot, payload: PortfolioEventPayload) {
        val quantityDelta = quantityDeltaOf(payload) ?: return
        val currentCost = snapshot.quantity.multiply(snapshot.costPrice)
        snapshot.quantity = snapshot.quantity.add(quantityDelta)
        if (snapshot.quantity.signum() <= 0) {
            snapshot.quantity = BigDecimal.ZERO
            snapshot.costPrice = BigDecimal.ZERO
            return
        }
        if (currentCost.signum() != 0) {
            snapshot.costPrice = currentCost.divide(snapshot.quantity, COST_PRICE_SCALE, RoundingMode.HALF_UP)
        }
    }

    private fun quantityDeltaOf(payload: PortfolioEventPayload): BigDecimal? {
        if (payload is QuantityAdjustmentPayload) {
            return payload.quantityDelta
        }
        if (payload is CorrectionPayload) {
            return payload.quantityDelta
        }
        return null
    }

    private fun saveSnapshot(userId: Long, instrumentId: InstrumentId, snapshot: Snapshot) {
        val holding = holdingRepository.findByUserAndInstrumentForUpdate(userId, instrumentId)
        if (snapshot.quantity.signum() <= 0) {
            if (holding != null) {
                holdingRepository.delete(holding)
            }
            return
        }
        val entity = holding ?: HoldingEntity().apply {
            this.userId = userId
            this.instrumentId = instrumentId.canonical
        }
        entity.quantity = snapshot.quantity
        entity.costPrice = snapshot.costPrice
        entity.currency = snapshot.currency
        holdingRepository.save(entity)
    }

    private fun marketDateOf(instrumentId: InstrumentId, trade: Trade): LocalDate {
        return tradeDateResolver.resolve(instrumentId, trade.tradedAt)
    }

    private class Snapshot(
        var currency: String,
    ) {
        var quantity: BigDecimal = BigDecimal.ZERO
        var costPrice: BigDecimal = BigDecimal.ZERO
    }

    private class ReplayAction private constructor(
        val date: LocalDate,
        val priority: Int,
        val trade: Trade?,
        val event: PortfolioEvent?,
    ) {
        companion object {
            fun event(date: LocalDate, event: PortfolioEvent): ReplayAction {
                return ReplayAction(date, EVENT_PRIORITY, null, event)
            }

            fun trade(date: LocalDate, trade: Trade): ReplayAction {
                return ReplayAction(date, TRADE_PRIORITY, trade, null)
            }
        }
    }

    companion object {
        private const val COST_PRICE_SCALE = 6
        private const val EVENT_PRIORITY = 0
        private const val TRADE_PRIORITY = 1
    }
}
