package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.currency.ExchangeRateProvider
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.portfolio.holding.pricing.PriceDateResolver
import com.lamprism.stoxio.portfolio.holding.pricing.TradePriceResolution
import com.lamprism.stoxio.portfolio.holding.pricing.TradePriceResolver
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionStaleException
import com.lamprism.stoxio.portfolio.trade.persistence.TradeEntity
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import java.math.BigDecimal
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Market-data backed pending trade settler.
 *
 * @author RollW
 */
@Service
class PendingTradeSettlerImpl(
    private val tradeRepository: TradeRepository,
    private val tradePriceResolver: TradePriceResolver,
    private val priceDateResolver: PriceDateResolver,
    private val exchangeRateProvider: ExchangeRateProvider,
    private val tradeDateResolver: TradeDateResolver,
    private val tradeConstraintsValidator: TradeConstraintsValidator,
    private val tradeStateWriter: TradeStateWriter,
    private val instrumentWatchCollector: InstrumentWatchCollector,
) : PendingTradeSettler {
    private val logger = LoggerFactory.getLogger(PendingTradeSettlerImpl::class.java)

    override fun settlePending(limit: Int): Int {
        var settled = 0
        for (trade in tradeRepository.findPending(limit)) {
            val action = runCatching {
                settlementAction(trade)
            }.onFailure { cause ->
                logger.info("Pending trade {} skipped: {}", trade.resourceId, cause.message)
            }.getOrNull() ?: continue
            when (action) {
                is PendingSettlement.PriceAvailable -> markPriceResolved(action)
                is PendingSettlement.SettlementReady -> {
                    if (settle(action.settlement)) {
                        settled++
                        if (action.settlement.side == TradeSide.BUY) {
                            instrumentWatchCollector.collect(action.settlement.instrumentId)
                        }
                    }
                }
            }
        }
        return settled
    }

    private fun settlementAction(trade: TradeEntity): PendingSettlement? {
        val instrumentId = InstrumentId.parse(trade.instrumentId)
        val priceResolution = priceResolution(trade, instrumentId) ?: return null
        if (priceResolution.price <= BigDecimal.ZERO) {
            return null
        }
        val nativeCurrency = InstrumentCurrency.of(instrumentId.type, instrumentId.region)
        val amount = Money.of(trade.amount, trade.inputCurrency)
        val fxRate = resolveFxRate(amount.currency, nativeCurrency, priceResolution.priceDate)
            ?: return PendingSettlement.PriceAvailable(trade.resourceId, priceResolution, nativeCurrency)
        val feeView = TradeFeeView.resolve(
            amount = amount,
            feeDetail = trade.feeDetail,
            nativeCurrency = nativeCurrency,
            amountFxRate = fxRate,
            rateDate = priceResolution.priceDate,
            exchangeRateProvider = exchangeRateProvider,
        )
            ?: return PendingSettlement.PriceAvailable(trade.resourceId, priceResolution, nativeCurrency)
        val quantity = trade.quantity ?: deriveQuantity(trade.side, feeView, priceResolution.price)
        val tradeDate = tradeDateResolver.resolve(instrumentId, trade.tradedAt)
        tradeConstraintsValidator.validateQuantity(instrumentId, tradeDate, trade.side, quantity)
        return PendingSettlement.SettlementReady(
            PendingTradeSettlement(
                resourceId = trade.resourceId,
                userId = trade.userId,
                instrumentId = instrumentId,
                side = trade.side,
                priceResolution = priceResolution,
                nativeCurrency = nativeCurrency,
                fxRate = fxRate,
                quantity = quantity,
            ),
        )
    }

    private fun priceResolution(trade: TradeEntity, instrumentId: InstrumentId): TradePriceResolution? {
        val price = trade.price
        val priceSource = trade.priceSource
        if (trade.status == TradeStatus.PENDING_FX && price != null && priceSource != null) {
            return TradePriceResolution(
                price = price,
                source = priceSource,
                priceDate = priceDateResolver.resolve(instrumentId, trade.tradedAt),
            )
        }
        return tradePriceResolver.resolveResolution(instrumentId, trade.tradedAt, null)
    }

    private fun markPriceResolved(action: PendingSettlement.PriceAvailable): Boolean {
        return tradeStateWriter.markPendingPriceResolved(
            action.resourceId,
            action.priceResolution,
            action.nativeCurrency,
        )
    }

    private fun settle(settlement: PendingTradeSettlement): Boolean {
        try {
            return tradeStateWriter.settlePending(settlement)
        } catch (_: HoldingLotProjectionStaleException) {
            logger.info(
                "Pending trade {} deferred because its holding projection remained stale",
                settlement.resourceId
            )
            return false
        }
    }

    private fun deriveQuantity(side: TradeSide, feeView: TradeFeeView, price: BigDecimal): BigDecimal {
        if (side == TradeSide.BUY) {
            return feeView.deriveBuyQuantity(price, QUANTITY_SCALE)
        }
        return feeView.deriveSellQuantity(price, QUANTITY_SCALE)
    }

    private fun resolveFxRate(from: String, to: String, date: LocalDate): BigDecimal? {
        if (from.equals(to, ignoreCase = true)) {
            return BigDecimal.ONE
        }
        return runCatching { exchangeRateProvider.rateOnDate(from, to, date) }.getOrNull()
    }

    private sealed interface PendingSettlement {
        data class PriceAvailable(
            val resourceId: String,
            val priceResolution: TradePriceResolution,
            val nativeCurrency: String,
        ) : PendingSettlement

        data class SettlementReady(val settlement: PendingTradeSettlement) : PendingSettlement
    }

    companion object {
        private const val QUANTITY_SCALE = 4
    }
}
