package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.event.PortfolioEventLog
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotEntity
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotRepository
import com.lamprism.stoxio.portfolio.trade.SettledTradeQuery
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.TradeSide
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Rebuilds open lots by replaying settled facts in market-date order.
 *
 * @author RollW
 */
@Service
class HoldingLotRefresherImpl(
    private val settledTradeQuery: SettledTradeQuery,
    private val portfolioEventLog: PortfolioEventLog,
    private val holdingLotRepository: HoldingLotRepository,
    private val tradeDateResolver: TradeDateResolver,
) : HoldingLotRefresher {

    @Transactional
    override fun refresh(userId: Long, instrumentId: InstrumentId) {
        val trades = settledTradeQuery.byUserAndInstrument(userId, instrumentId)
        val events = portfolioEventLog.byUser(userId, instrumentId)
        val lots = replay(instrumentId, trades, events)
        saveLots(userId, instrumentId, lots)
    }

    private fun replay(
        instrumentId: InstrumentId,
        trades: List<Trade>,
        events: List<PortfolioEvent>,
    ): List<LotState> {
        val actions = ArrayList<ReplayAction>()
        trades.mapTo(actions) { trade -> ReplayAction.trade(marketDateOf(instrumentId, trade), trade) }
        events.mapTo(actions) { event -> ReplayAction.event(event.eventDate, event) }
        actions.sortWith(compareBy<ReplayAction> { it.date }.thenBy { it.priority })
        val ledger = LotLedger(InstrumentCurrency.of(instrumentId.type, instrumentId.region))
        for (action in actions) {
            applyAction(ledger, action)
        }
        return ledger.activeLots()
    }

    private fun applyAction(ledger: LotLedger, action: ReplayAction) {
        val trade = action.trade
        if (trade != null) {
            applyTrade(ledger, action.date, trade)
            return
        }
        val event = action.event ?: return
        applyPortfolioEvent(ledger, event)
    }

    private fun applyTrade(ledger: LotLedger, acquiredDate: LocalDate, trade: Trade) {
        val quantity = trade.quantity ?: return
        val price = trade.price ?: return
        if (trade.side == TradeSide.SELL) {
            ledger.consume(quantity)
            return
        }
        val holdingCost = nativeHoldingCostOf(trade, quantity, price)
        ledger.add(
            LotState(
                acquiredDate = acquiredDate,
                quantity = quantity,
                costPrice = holdingCost.amount.divide(quantity, COST_PRICE_SCALE, RoundingMode.HALF_UP),
                currency = holdingCost.currency,
            ),
        )
    }

    private fun nativeHoldingCostOf(trade: Trade, quantity: BigDecimal, price: Money): Money {
        val fxRate = trade.fxRate
        if (fxRate != null) {
            return Money.of(trade.amount.amount.abs().multiply(fxRate), price.currency)
        }
        return Money.of(quantity.multiply(price.amount), price.currency)
    }

    private fun applyPortfolioEvent(ledger: LotLedger, event: PortfolioEvent) {
        val quantityDelta = event.payload.quantityChange()
        if (quantityDelta.signum() == 0) {
            return
        }
        ledger.adjustQuantity(event.eventDate, quantityDelta)
    }

    private fun saveLots(userId: Long, instrumentId: InstrumentId, lots: List<LotState>) {
        val existing = holdingLotRepository.findByUserAndInstrumentForUpdate(userId, instrumentId)
        if (existing.isNotEmpty()) {
            holdingLotRepository.deleteAll(existing)
        }
        val entities = lots
            .filter { it.quantity.signum() > 0 }
            .map { lot ->
                HoldingLotEntity().apply {
                    this.userId = userId
                    this.instrumentId = instrumentId.canonical
                    acquiredDate = lot.acquiredDate
                    quantity = lot.quantity
                    costPrice = lot.costPrice
                    currency = lot.currency
                }
            }
        holdingLotRepository.saveAll(entities)
    }

    private fun marketDateOf(instrumentId: InstrumentId, trade: Trade): LocalDate {
        return tradeDateResolver.resolve(instrumentId, trade.tradedAt)
    }

    private class LotLedger(
        var currency: String,
    ) {
        private val lots = ArrayList<LotState>()

        fun add(lot: LotState) {
            currency = lot.currency
            lots.add(lot)
        }

        fun consume(quantity: BigDecimal) {
            var remaining = quantity
            while (remaining.signum() > 0 && lots.isNotEmpty()) {
                val lot = lots.first()
                if (lot.quantity <= remaining) {
                    remaining = remaining.subtract(lot.quantity)
                    lots.removeAt(0)
                    continue
                }
                lot.quantity = lot.quantity.subtract(remaining)
                remaining = BigDecimal.ZERO
            }
        }

        fun adjustQuantity(eventDate: LocalDate, quantityDelta: BigDecimal) {
            val currentQuantity = totalQuantity()
            val nextQuantity = currentQuantity.add(quantityDelta)
            if (nextQuantity.signum() <= 0) {
                lots.clear()
                return
            }
            if (currentQuantity.signum() == 0) {
                lots.add(
                    LotState(
                        acquiredDate = eventDate,
                        quantity = nextQuantity,
                        costPrice = BigDecimal.ZERO,
                        currency = currency,
                    ),
                )
                return
            }
            scaleOpenLots(nextQuantity, currentQuantity)
        }

        private fun scaleOpenLots(nextQuantity: BigDecimal, currentQuantity: BigDecimal) {
            val factor = nextQuantity.divide(currentQuantity, CALC_SCALE, RoundingMode.HALF_UP)
            var allocated = BigDecimal.ZERO
            for (index in lots.indices) {
                val lot = lots[index]
                val nextLotQuantity = if (index == lots.lastIndex) {
                    nextQuantity.subtract(allocated)
                } else {
                    lot.quantity.multiply(factor).setScale(QUANTITY_SCALE, RoundingMode.HALF_UP)
                }
                allocated = allocated.add(nextLotQuantity)
                lot.restateQuantity(nextLotQuantity)
            }
            lots.removeIf { it.quantity.signum() <= 0 }
        }

        private fun totalQuantity(): BigDecimal {
            return lots.fold(BigDecimal.ZERO) { total, lot -> total.add(lot.quantity) }
        }

        fun activeLots(): List<LotState> {
            return lots.filter { it.quantity.signum() > 0 }
        }
    }

    private class LotState(
        val acquiredDate: LocalDate,
        var quantity: BigDecimal,
        var costPrice: BigDecimal,
        val currency: String,
    ) {
        fun restateQuantity(nextQuantity: BigDecimal) {
            if (nextQuantity.signum() <= 0) {
                quantity = BigDecimal.ZERO
                costPrice = BigDecimal.ZERO
                return
            }
            val currentCost = quantity.multiply(costPrice)
            quantity = nextQuantity
            costPrice = currentCost.divide(nextQuantity, COST_PRICE_SCALE, RoundingMode.HALF_UP)
        }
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
        private const val CALC_SCALE = 10
        private const val COST_PRICE_SCALE = 6
        private const val QUANTITY_SCALE = 6
        private const val EVENT_PRIORITY = 0
        private const val TRADE_PRIORITY = 1
    }
}
