package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.currency.ExchangeRateProvider
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
import com.lamprism.stoxio.market.instrument.InstrumentWatchlist
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlRefresher
import com.lamprism.stoxio.portfolio.holding.HoldingLotRefresher
import com.lamprism.stoxio.portfolio.holding.PositionAvailability
import com.lamprism.stoxio.portfolio.holding.PriceDateResolver
import com.lamprism.stoxio.portfolio.holding.TradePriceResolution
import com.lamprism.stoxio.portfolio.holding.TradePriceResolver
import com.lamprism.stoxio.portfolio.trade.persistence.TradeEntity
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import java.math.BigDecimal
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.transaction.support.TransactionTemplate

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
    private val holdingLotRefresher: HoldingLotRefresher,
    private val dailyPnlRefresher: DailyPnlRefresher,
    private val positionAvailability: PositionAvailability,
    private val tradeDateResolver: TradeDateResolver,
    private val tradeConstraintsValidator: TradeConstraintsValidator,
    private val instrumentRegistry: InstrumentRegistry,
    private val instrumentWatchlist: InstrumentWatchlist,
    private val transactionTemplate: TransactionTemplate,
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
                    if (settle(action)) {
                        settled++
                        if (action.side == TradeSide.BUY) {
                            ensureCollected(action.instrumentId)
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
            resourceId = trade.resourceId,
            userId = trade.userId,
            instrumentId = instrumentId,
            side = trade.side,
            priceResolution = priceResolution,
            nativeCurrency = nativeCurrency,
            fxRate = fxRate,
            quantity = quantity,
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
        return transactionTemplate.execute {
            val entity = tradeRepository.findByResourceId(action.resourceId) ?: return@execute false
            if (entity.status != TradeStatus.PENDING_PRICE) {
                return@execute false
            }
            entity.status = TradeStatus.PENDING_FX
            entity.price = action.priceResolution.price
            entity.priceCurrency = action.nativeCurrency
            entity.priceSource = action.priceResolution.source
            tradeRepository.save(entity)
            true
        }
    }

    private fun settle(action: PendingSettlement.SettlementReady): Boolean {
        return transactionTemplate.execute {
            val entity = tradeRepository.findByResourceId(action.resourceId) ?: return@execute false
            if (entity.status != TradeStatus.PENDING_PRICE && entity.status != TradeStatus.PENDING_FX) {
                return@execute false
            }
            requireSellable(action.userId, action.instrumentId, action.side, action.quantity)
            entity.status = TradeStatus.SETTLED
            entity.quantity = action.quantity
            entity.price = action.priceResolution.price
            entity.priceCurrency = action.nativeCurrency
            entity.priceSource = action.priceResolution.source
            entity.fxRate = action.fxRate
            tradeRepository.save(entity)
            holdingLotRefresher.refresh(action.userId, action.instrumentId)
            refreshDailyPnlAfterCommit(action.userId)
            true
        }
    }

    private fun requireSellable(
        userId: Long,
        instrumentId: InstrumentId,
        side: TradeSide,
        quantity: BigDecimal,
    ) {
        if (side != TradeSide.SELL) {
            return
        }
        positionAvailability.requireSellable(userId, instrumentId, quantity)
    }

    private fun ensureCollected(instrumentId: InstrumentId) {
        runCatching {
            val name = instrumentRegistry.register(instrumentId)?.name?.takeIf { it.isNotBlank() } ?: instrumentId.code
            instrumentWatchlist.markWatched(instrumentId, name)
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

    private fun refreshDailyPnlAfterCommit(userId: Long) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            dailyPnlRefresher.refresh(userId)
            return
        }
        TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
            override fun afterCommit() {
                dailyPnlRefresher.refresh(userId)
            }
        })
    }

    private sealed interface PendingSettlement {
        data class PriceAvailable(
            val resourceId: String,
            val priceResolution: TradePriceResolution,
            val nativeCurrency: String,
        ) : PendingSettlement

        data class SettlementReady(
            val resourceId: String,
            val userId: Long,
            val instrumentId: InstrumentId,
            val side: TradeSide,
            val priceResolution: TradePriceResolution,
            val nativeCurrency: String,
            val fxRate: BigDecimal,
            val quantity: BigDecimal,
        ) : PendingSettlement
    }

    companion object {
        private const val QUANTITY_SCALE = 4
    }
}
