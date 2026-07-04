package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.currency.ExchangeRateProvider
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
import com.lamprism.stoxio.market.instrument.InstrumentWatchlist
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlRefresher
import com.lamprism.stoxio.portfolio.holding.HoldablePolicy
import com.lamprism.stoxio.portfolio.holding.HoldingSnapshotRefresher
import com.lamprism.stoxio.portfolio.holding.TradePriceResolution
import com.lamprism.stoxio.portfolio.holding.TradePriceResolver
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingEntity
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingRepository
import com.lamprism.stoxio.portfolio.trade.persistence.TradeEntity
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.OffsetDateTime
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.transaction.support.TransactionTemplate

/**
 * Repository-backed trade provider.
 *
 * @author RollW
 */
@Service
class TradeProviderImpl(
    private val tradeRepository: TradeRepository,
    private val holdingRepository: HoldingRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val tradePriceResolver: TradePriceResolver,
    private val tradeDateResolver: TradeDateResolver,
    private val exchangeRateProvider: ExchangeRateProvider,
    private val dailyPnlRefresher: DailyPnlRefresher,
    private val holdingSnapshotRefresher: HoldingSnapshotRefresher,
    private val tradeFeeDetailResolver: TradeFeeDetailResolver,
    private val tradeConstraintsValidator: TradeConstraintsValidator,
    private val instrumentRegistry: InstrumentRegistry,
    private val instrumentWatchlist: InstrumentWatchlist,
    private val transactionTemplate: TransactionTemplate,
) : TradeProvider {

    override fun place(
        userId: Long,
        instrumentId: InstrumentId,
        amount: Money,
        tradedAt: OffsetDateTime,
        manualPrice: BigDecimal?,
        quantity: BigDecimal?,
        feeDetail: FeeDetail?,
        totalFee: Money?,
    ): Trade {
        val tradeDate = tradeDateResolver.resolve(instrumentId, tradedAt)
        val resolvedFeeDetail = tradeFeeDetailResolver.resolve(
            instrumentId = instrumentId,
            tradeDate = tradeDate,
            tradeAmount = positiveMoney(amount),
            feeDetail = feeDetail,
            totalFee = totalFee,
        )
        validateTrade(amount, manualPrice, quantity)
        TradeFeeView.validateForInputAmount(amount, resolvedFeeDetail)
        requireHoldable(instrumentId)
        val side = sideOf(amount)
        tradeConstraintsValidator.validateBeforePricing(
            instrumentId = instrumentId,
            tradeDate = tradeDate,
            amount = positiveMoney(amount),
            side = side,
            quantity = quantity,
        )
        val priceResolution = tradePriceResolver.resolveResolution(
            instrumentId,
            tradedAt,
            manualPrice,
        )
        if (priceResolution == null) {
            return transactionTemplate.execute {
                savePendingTrade(userId, instrumentId, amount, tradedAt, resolvedFeeDetail, side)
            }
        }
        requirePositivePrice(priceResolution)
        val nativeCurrency = nativeCurrencyOf(instrumentId)
        val fxRate = resolveFxRate(amount.currency, nativeCurrency, priceResolution.priceDate)
        if (fxRate == null) {
            return transactionTemplate.execute {
                savePendingFxTrade(
                    userId = userId,
                    instrumentId = instrumentId,
                    amount = amount,
                    tradedAt = tradedAt,
                    feeDetail = resolvedFeeDetail,
                    side = side,
                    priceResolution = priceResolution,
                    nativeCurrency = nativeCurrency,
                )
            }
        }
        val feeView = TradeFeeView.resolve(
            amount = amount,
            feeDetail = resolvedFeeDetail,
            nativeCurrency = nativeCurrency,
            amountFxRate = fxRate,
            rateDate = priceResolution.priceDate,
            exchangeRateProvider = exchangeRateProvider,
        )
        if (feeView == null) {
            return transactionTemplate.execute {
                savePendingFxTrade(
                    userId = userId,
                    instrumentId = instrumentId,
                    amount = amount,
                    tradedAt = tradedAt,
                    feeDetail = resolvedFeeDetail,
                    side = side,
                    priceResolution = priceResolution,
                    nativeCurrency = nativeCurrency,
                )
            }
        }
        val tradeQuantity = quantity ?: deriveQuantity(side, feeView, priceResolution.price)
        tradeConstraintsValidator.validateQuantity(
            instrumentId = instrumentId,
            tradeDate = tradeDate,
            side = side,
            quantity = tradeQuantity,
        )
        val trade = transactionTemplate.execute {
            settleTrade(
                userId = userId,
                instrumentId = instrumentId,
                amount = amount,
                tradedAt = tradedAt,
                feeDetail = resolvedFeeDetail,
                side = side,
                quantity = tradeQuantity,
                feeView = feeView,
                priceResolution = priceResolution,
                nativeCurrency = nativeCurrency,
                fxRate = fxRate,
            )
        }
        if (side == TradeSide.BUY) {
            ensureCollected(instrumentId)
        }
        return trade
    }

    private fun settleTrade(
        userId: Long,
        instrumentId: InstrumentId,
        amount: Money,
        tradedAt: OffsetDateTime,
        feeDetail: FeeDetail?,
        side: TradeSide,
        quantity: BigDecimal,
        feeView: TradeFeeView,
        priceResolution: TradePriceResolution,
        nativeCurrency: String,
        fxRate: BigDecimal,
    ): Trade {
        if (side == TradeSide.BUY) {
            applyBuy(userId, instrumentId, quantity, feeView.holdingCost(), nativeCurrency)
        } else {
            applySell(userId, instrumentId, quantity)
        }
        val trade = saveSettledTrade(
            userId = userId,
            instrumentId = instrumentId,
            amount = amount,
            tradedAt = tradedAt,
            feeDetail = feeDetail,
            side = side,
            quantity = quantity,
            priceResolution = priceResolution,
            nativeCurrency = nativeCurrency,
            fxRate = fxRate,
        )
        holdingSnapshotRefresher.refresh(userId, instrumentId)
        refreshDailyPnlAfterCommit(userId)
        return trade
    }

    override fun get(userId: Long, tradeId: String): Trade {
        val entity = tradeRepository.findByResourceIdAndUserId(tradeId, userId)
            ?: throw StoxioException(PortfolioErrorCode.ERROR_TRADE_NOT_FOUND)
        return entity.toTrade()
    }

    override fun list(
        userId: Long,
        instrumentId: InstrumentId?,
        side: TradeSide?,
        status: TradeStatus?,
        startTime: OffsetDateTime?,
        endTime: OffsetDateTime?,
        limit: Int?,
    ): List<Trade> {
        return tradeRepository.findByUserId(
            userId = userId,
            instrumentId = instrumentId,
            side = side,
            status = status,
            startTime = startTime,
            endTime = endTime,
            limit = limit,
        ).map { it.toTrade() }
    }

    override fun page(
        userId: Long,
        pageRequest: PageRequest,
        instrumentId: InstrumentId?,
        side: TradeSide?,
        status: TradeStatus?,
        startTime: OffsetDateTime?,
        endTime: OffsetDateTime?,
    ): Page<Trade> {
        return tradeRepository.findByUserId(
            userId = userId,
            pageRequest = pageRequest,
            instrumentId = instrumentId,
            side = side,
            status = status,
            startTime = startTime,
            endTime = endTime,
        ).map { it.toTrade() }
    }

    private fun savePendingTrade(
        userId: Long,
        instrumentId: InstrumentId,
        amount: Money,
        tradedAt: OffsetDateTime,
        feeDetail: FeeDetail?,
        side: TradeSide,
    ): Trade {
        val entity = TradeEntity().apply {
            resourceId = identifierGenerator.nextId()
            this.userId = userId
            this.instrumentId = instrumentId.canonical
            this.side = side
            status = TradeStatus.PENDING_PRICE
            this.amount = positiveMoney(amount).amount
            inputCurrency = amount.currency
            this.feeDetail = feeDetail
            this.tradedAt = tradedAt
        }
        return tradeRepository.save(entity).toTrade()
    }

    private fun saveSettledTrade(
        userId: Long,
        instrumentId: InstrumentId,
        amount: Money,
        tradedAt: OffsetDateTime,
        feeDetail: FeeDetail?,
        side: TradeSide,
        quantity: BigDecimal,
        priceResolution: TradePriceResolution,
        nativeCurrency: String,
        fxRate: BigDecimal,
    ): Trade {
        val entity = TradeEntity().apply {
            resourceId = identifierGenerator.nextId()
            this.userId = userId
            this.instrumentId = instrumentId.canonical
            this.side = side
            status = TradeStatus.SETTLED
            this.amount = positiveMoney(amount).amount
            inputCurrency = amount.currency
            this.quantity = quantity
            price = priceResolution.price
            priceCurrency = nativeCurrency
            priceSource = priceResolution.source
            this.fxRate = fxRate
            this.feeDetail = feeDetail
            this.tradedAt = tradedAt
        }
        return tradeRepository.save(entity).toTrade()
    }

    private fun savePendingFxTrade(
        userId: Long,
        instrumentId: InstrumentId,
        amount: Money,
        tradedAt: OffsetDateTime,
        feeDetail: FeeDetail?,
        side: TradeSide,
        priceResolution: TradePriceResolution,
        nativeCurrency: String,
    ): Trade {
        val entity = TradeEntity().apply {
            resourceId = identifierGenerator.nextId()
            this.userId = userId
            this.instrumentId = instrumentId.canonical
            this.side = side
            status = TradeStatus.PENDING_FX
            this.amount = positiveMoney(amount).amount
            inputCurrency = amount.currency
            price = priceResolution.price
            priceCurrency = nativeCurrency
            priceSource = priceResolution.source
            this.feeDetail = feeDetail
            this.tradedAt = tradedAt
        }
        return tradeRepository.save(entity).toTrade()
    }

    private fun applyBuy(
        userId: Long,
        instrumentId: InstrumentId,
        quantity: BigDecimal,
        holdingCost: Money,
        currency: String,
    ) {
        val holding = holdingRepository.findByUserAndInstrumentForUpdate(userId, instrumentId)
        if (holding == null) {
            val created = HoldingEntity().apply {
                this.userId = userId
                this.instrumentId = instrumentId.canonical
                this.quantity = quantity
                costPrice = holdingCost.amount.divide(quantity, COST_PRICE_SCALE, RoundingMode.HALF_UP)
                this.currency = currency
            }
            holdingRepository.save(created)
            return
        }
        val currentCost = holding.quantity.multiply(holding.costPrice)
        val addedCost = holdingCost.amount
        val nextQuantity = holding.quantity.add(quantity)
        holding.quantity = nextQuantity
        holding.costPrice = currentCost.add(addedCost).divide(nextQuantity, COST_PRICE_SCALE, RoundingMode.HALF_UP)
        holding.currency = currency
        holdingRepository.save(holding)
    }

    private fun applySell(userId: Long, instrumentId: InstrumentId, quantity: BigDecimal) {
        val holding = holdingRepository.findByUserAndInstrumentForUpdate(userId, instrumentId)
            ?: throw StoxioException(PortfolioErrorCode.ERROR_HOLDING_NOT_FOUND)
        if (holding.quantity < quantity) {
            throw StoxioException(PortfolioErrorCode.ERROR_INSUFFICIENT_QUANTITY)
        }
        val nextQuantity = holding.quantity.subtract(quantity)
        if (nextQuantity.signum() == 0) {
            holdingRepository.delete(holding)
            return
        }
        holding.quantity = nextQuantity
        holdingRepository.save(holding)
    }

    private fun ensureCollected(instrumentId: InstrumentId) {
        runCatching {
            val name = instrumentRegistry.register(instrumentId)?.name?.takeIf { it.isNotBlank() } ?: instrumentId.code
            instrumentWatchlist.markWatched(instrumentId, name)
        }
    }

    private fun requireHoldable(instrumentId: InstrumentId) {
        if (!HoldablePolicy.isHoldable(instrumentId.type)) {
            throw StoxioException(PortfolioErrorCode.ERROR_INSTRUMENT_NOT_HOLDABLE)
        }
    }

    private fun validateTrade(amount: Money, manualPrice: BigDecimal?, quantity: BigDecimal?) {
        if (amount.isZero()) {
            throw StoxioException(PortfolioErrorCode.ERROR_INVALID_TRADE_REQUEST)
        }
        manualPrice?.let {
            if (it <= BigDecimal.ZERO) {
                throw StoxioException(PortfolioErrorCode.ERROR_INVALID_TRADE_REQUEST)
            }
        }
        quantity?.let {
            if (it <= BigDecimal.ZERO) {
                throw StoxioException(PortfolioErrorCode.ERROR_INVALID_TRADE_REQUEST)
            }
        }
    }

    private fun requirePositivePrice(priceResolution: TradePriceResolution) {
        if (priceResolution.price <= BigDecimal.ZERO) {
            throw StoxioException(PortfolioErrorCode.ERROR_PRICE_UNAVAILABLE)
        }
    }

    private fun sideOf(amount: Money): TradeSide {
        if (amount.isPositive()) {
            return TradeSide.BUY
        }
        return TradeSide.SELL
    }

    private fun deriveQuantity(side: TradeSide, feeView: TradeFeeView, price: BigDecimal): BigDecimal {
        if (side == TradeSide.BUY) {
            return feeView.deriveBuyQuantity(price, QUANTITY_SCALE)
        }
        return feeView.deriveSellQuantity(price, QUANTITY_SCALE)
    }

    private fun positiveMoney(amount: Money): Money {
        if (amount.isPositive()) {
            return amount
        }
        return amount.negate()
    }

    private fun nativeCurrencyOf(instrumentId: InstrumentId): String {
        return InstrumentCurrency.of(instrumentId.type, instrumentId.region)
    }

    private fun resolveFxRate(from: String, to: String, date: LocalDate): BigDecimal? {
        if (from.equals(to, ignoreCase = true)) {
            return BigDecimal.ONE
        }
        return exchangeRateProvider.rateOnDate(from, to, date)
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

    companion object {
        private const val QUANTITY_SCALE = 4
        private const val COST_PRICE_SCALE = 6
    }
}
