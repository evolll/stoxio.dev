package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.ExchangeRateProvider
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentCurrency
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.TradingCalendar
import com.lamprism.stoxio.market.WatchlistService
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlRefresher
import com.lamprism.stoxio.portfolio.holding.Holding
import com.lamprism.stoxio.portfolio.holding.HoldingProvider
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingEntity
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingRepository
import com.lamprism.stoxio.portfolio.transaction.TransactionRecorder
import com.lamprism.stoxio.portfolio.transaction.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.OffsetDateTime
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

/**
 * Default holding provider backed by the holding and transaction_record tables. Each buy creates a
 * distinct lot; selling consumes lots in FIFO order (oldest buy date first).
 *
 * A trade is entered as a signed money amount and a time, not a share count: the unit price is
 * resolved from market data and the quantity is computed on the backend. A lot is stored in its
 * instrument's native currency. When a trade is entered in another currency, the amount is converted
 * at the trade-date rate and the transaction record keeps the entered currency and the locked rate.
 *
 * @author RollW
 */
@Service
class HoldingProviderImpl(
    private val holdingRepository: HoldingRepository,
    private val marketQuery: MarketQuery,
    private val exchangeRateProvider: ExchangeRateProvider,
    private val identifierGenerator: IdentifierGenerator,
    private val tradePriceResolver: TradePriceResolver,
    private val transactionRecorder: TransactionRecorder,
    private val dailyPnlRefresher: DailyPnlRefresher,
    private val watchlistService: WatchlistService,
    private val tradingCalendar: TradingCalendar,
) : HoldingProvider {

    @Transactional
    override fun trade(
        userId: Long,
        instrumentId: InstrumentId,
        amount: Money,
        time: OffsetDateTime,
        manualPrice: BigDecimal?,
    ): List<Holding> {
        if (amount.isZero()) {
            return emptyList()
        }
        requireHoldable(instrumentId)
        requireTradingDay(instrumentId, time.toLocalDate())

        val affected = if (amount.isPositive()) {
            listOf(executeBuy(userId, instrumentId, amount, time, manualPrice))
        } else {
            executeSell(userId, instrumentId, amount.negate(), time, manualPrice)
        }
        refreshDailyPnlAfterCommit(userId)
        return affected
    }

    @Transactional
    override fun remove(userId: Long, instrumentId: InstrumentId) {
        val lots = holdingRepository.findActiveLotsByUserAndInstrument(userId, instrumentId)
        if (lots.isEmpty()) {
            throw StoxioException(PortfolioErrorCode.ERROR_HOLDING_NOT_FOUND)
        }
        holdingRepository.deleteAll(lots)
    }

    override fun listHoldings(userId: Long): List<Holding> =
        holdingRepository.findByUser(userId).map { it.toHolding() }

    private fun executeBuy(
        userId: Long,
        id: InstrumentId,
        amount: Money,
        buyTime: OffsetDateTime,
        manualPrice: BigDecimal?,
    ): Holding {
        val buyDate = buyTime.toLocalDate()
        val nativeUnitPrice = tradePriceResolver.resolve(id, buyTime, manualPrice)
            ?: throw StoxioException(PortfolioErrorCode.ERROR_PRICE_UNAVAILABLE)
        if (nativeUnitPrice <= BigDecimal.ZERO) {
            throw StoxioException(PortfolioErrorCode.ERROR_PRICE_UNAVAILABLE)
        }

        val nativeCurrency = nativeCurrencyOf(id)
        val entered = amount.currency
        val fxRate = resolveFxRate(entered, nativeCurrency, buyDate)
        val nativeAmount = amount.amount.multiply(fxRate)
        val quantity = nativeAmount.divide(nativeUnitPrice, QUANTITY_SCALE, RoundingMode.HALF_UP)

        val lot = HoldingEntity().apply {
            this.id = identifierGenerator.nextId()
            this.userId = userId
            this.instrumentId = id.canonical
            this.quantity = quantity
            this.costPrice = nativeUnitPrice
            this.currency = nativeCurrency
            this.buyDate = buyDate
        }
        holdingRepository.save(lot)

        transactionRecorder.record(
            userId = userId,
            instrumentId = id,
            type = TransactionType.BUY,
            quantity = quantity,
            price = nativeUnitPrice,
            currency = entered,
            fxRate = fxRate,
            txDate = buyDate,
        )

        // A held instrument must be collected on schedule even if the user never added it to a
        // watchlist, so mark it watched in the market catalog. The market module cannot read
        // holdings (it does not depend on portfolio), so the dependency runs this way instead.
        ensureCollected(id)

        return lot.toHolding()
    }

    /**
     * Marks [id] as watched in the market catalog so the scheduler collects it. Best effort:
     * a failure here must not roll back the trade, and the display name is resolved from the
     * instrument record when available, falling back to the bare code.
     */
    private fun ensureCollected(id: InstrumentId) {
        runCatching {
            val name = marketQuery.findInstrument(id)?.name?.takeIf { it.isNotBlank() } ?: id.code
            watchlistService.markWatched(id, name)
        }
    }

    private fun executeSell(
        userId: Long,
        id: InstrumentId,
        amount: Money,
        sellTime: OffsetDateTime,
        manualPrice: BigDecimal?,
    ): List<Holding> {
        val lots = holdingRepository.findActiveLotsByUserAndInstrument(userId, id)
        if (lots.isEmpty()) {
            throw StoxioException(PortfolioErrorCode.ERROR_HOLDING_NOT_FOUND)
        }

        val sellPrice = tradePriceResolver.resolve(id, sellTime, manualPrice)
            ?: throw StoxioException(PortfolioErrorCode.ERROR_PRICE_UNAVAILABLE)
        if (sellPrice <= BigDecimal.ZERO) {
            throw StoxioException(PortfolioErrorCode.ERROR_PRICE_UNAVAILABLE)
        }

        val nativeCurrency = lots.first().currency
        val entered = amount.currency
        val fxRate = resolveFxRate(entered, nativeCurrency, sellTime.toLocalDate())
        val nativeAmount = amount.amount.multiply(fxRate)
        val quantity = nativeAmount.divide(sellPrice, QUANTITY_SCALE, RoundingMode.HALF_UP)
        val totalRemaining = lots.sumOf { it.quantity }
        if (totalRemaining < quantity) {
            throw StoxioException(PortfolioErrorCode.ERROR_INSUFFICIENT_QUANTITY)
        }

        var remainingToSell = quantity
        val affected = mutableListOf<HoldingEntity>()

        for (lot in lots) {
            if (remainingToSell <= BigDecimal.ZERO) {
                break
            }
            val take = remainingToSell.min(lot.quantity)
            lot.quantity = lot.quantity.subtract(take)
            remainingToSell = remainingToSell.subtract(take)
            holdingRepository.save(lot)
            affected.add(lot)
        }

        transactionRecorder.record(
            userId = userId,
            instrumentId = id,
            type = TransactionType.SELL,
            quantity = quantity,
            price = sellPrice,
            currency = entered,
            fxRate = fxRate,
            txDate = sellTime.toLocalDate(),
        )

        return affected.map { it.toHolding() }
    }

    private fun requireHoldable(id: InstrumentId) {
        if (!HoldablePolicy.isHoldable(id.type)) {
            throw StoxioException(PortfolioErrorCode.ERROR_INSTRUMENT_NOT_HOLDABLE)
        }
    }

    /**
     * Rejects a trade dated on a non-trading day for the instrument's market. Holdings can only move
     * on a session, so a buy or sell stamped on a weekend or holiday has no price and must be blocked.
     */
    private fun requireTradingDay(id: InstrumentId, date: LocalDate) {
        if (!tradingCalendar.isTradingDay(id.region, date)) {
            throw StoxioException(PortfolioErrorCode.ERROR_NOT_TRADING_DAY)
        }
    }

    private fun nativeCurrencyOf(id: InstrumentId): String {
        return InstrumentCurrency.of(id.type, id.region)
    }

    private fun resolveFxRate(from: String, to: String, date: LocalDate): BigDecimal {
        if (from.equals(to, ignoreCase = true)) {
            return BigDecimal.ONE
        }
        return exchangeRateProvider.rateOnDate(from, to, date) ?: BigDecimal.ONE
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
        // Fractional units are allowed because a fixed money amount rarely buys a whole number of
        // shares; four places matches the holding table's quantity precision.
        private const val QUANTITY_SCALE = 4
    }
}
