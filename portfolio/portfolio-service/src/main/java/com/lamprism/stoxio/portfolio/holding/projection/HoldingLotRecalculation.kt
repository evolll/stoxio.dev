package com.lamprism.stoxio.portfolio.holding.projection

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.holding.HoldingLot
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.TradeSide
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.ArrayDeque
import org.springframework.stereotype.Component

/**
 * Pure calculation engine that projects ordered trade and portfolio event streams into open lots.
 *
 * @author RollW
 */
@Component
class HoldingLotRecalculation(
    private val tradeDateResolver: TradeDateResolver,
) {

    fun calculate(
        userId: Long,
        instrumentId: InstrumentId,
        trades: Iterator<Trade>,
        events: Iterator<PortfolioEvent>,
    ): List<HoldingLot> {
        val ledger = LotLedger(InstrumentCurrency.of(instrumentId.type, instrumentId.region))
        var nextTrade = trades.nextOrNull()?.let { trade -> DatedTrade(marketDateOf(instrumentId, trade), trade) }
        var nextEvent = events.nextOrNull()
        while (nextTrade != null || nextEvent != null) {
            val event = nextEvent
            val datedTrade = nextTrade
            if (event != null && (datedTrade == null || event.eventDate <= datedTrade.date)) {
                applyPortfolioEvent(ledger, event)
                nextEvent = events.nextOrNull()
                continue
            }
            if (datedTrade == null) {
                continue
            }
            applyTrade(ledger, datedTrade.date, datedTrade.trade)
            nextTrade = trades.nextOrNull()?.let { trade -> DatedTrade(marketDateOf(instrumentId, trade), trade) }
        }
        return ledger.activeLots(userId, instrumentId)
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

    private fun marketDateOf(instrumentId: InstrumentId, trade: Trade): LocalDate {
        return tradeDateResolver.resolve(instrumentId, trade.tradedAt)
    }

    private fun <T> Iterator<T>.nextOrNull(): T? {
        if (!hasNext()) {
            return null
        }
        return next()
    }

    private class DatedTrade(
        val date: LocalDate,
        val trade: Trade,
    )

    private class LotLedger(
        var currency: String,
    ) {
        private val lots = ArrayDeque<LotState>()

        fun add(lot: LotState) {
            currency = lot.currency
            lots.addLast(lot)
        }

        fun consume(quantity: BigDecimal) {
            var remaining = quantity
            while (remaining.signum() > 0 && lots.isNotEmpty()) {
                val lot = lots.first()
                if (lot.quantity <= remaining) {
                    remaining = remaining.subtract(lot.quantity)
                    lots.removeFirst()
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
                lots.addLast(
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

        fun activeLots(userId: Long, instrumentId: InstrumentId): List<HoldingLot> {
            return lots.asSequence().filter { it.quantity.signum() > 0 }.map { lot ->
                HoldingLot(
                    userId = userId,
                    instrumentId = instrumentId,
                    acquiredDate = lot.acquiredDate,
                    quantity = lot.quantity,
                    costPrice = lot.costPrice,
                    currency = lot.currency,
                )
            }.toList()
        }

        private fun scaleOpenLots(nextQuantity: BigDecimal, currentQuantity: BigDecimal) {
            val orderedLots = lots.toList()
            val factor = nextQuantity.divide(currentQuantity, CALC_SCALE, RoundingMode.HALF_UP)
            var allocated = BigDecimal.ZERO
            for (index in orderedLots.indices) {
                val lot = orderedLots[index]
                val nextLotQuantity = if (index == orderedLots.lastIndex) {
                    nextQuantity.subtract(allocated)
                } else {
                    lot.quantity.multiply(factor).setScale(QUANTITY_SCALE, RoundingMode.HALF_UP)
                }
                allocated = allocated.add(nextLotQuantity)
                lot.restateQuantity(nextLotQuantity)
            }
            lots.clear()
            orderedLots.filterTo(lots) { it.quantity.signum() > 0 }
        }

        private fun totalQuantity(): BigDecimal {
            return lots.fold(BigDecimal.ZERO) { total, lot -> total.add(lot.quantity) }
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

    companion object {
        private const val CALC_SCALE = 10
        private const val COST_PRICE_SCALE = 6
        private const val QUANTITY_SCALE = 6
    }
}
