package com.lamprism.stoxio.portfolio.service

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.ExchangeRateProvider
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.TradingCalendar
import com.lamprism.stoxio.market.WatchlistService
import com.lamprism.stoxio.portfolio.Holding
import com.lamprism.stoxio.portfolio.HoldingProvider
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.TransactionType
import com.lamprism.stoxio.portfolio.persistence.HoldingEntity
import com.lamprism.stoxio.portfolio.persistence.HoldingRepository
import com.lamprism.stoxio.portfolio.persistence.TransactionRecordEntity
import com.lamprism.stoxio.portfolio.persistence.TransactionRecordRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.OffsetDateTime
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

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
    private val transactionRepository: TransactionRecordRepository,
    private val marketQuery: MarketQuery,
    private val exchangeRateProvider: ExchangeRateProvider,
    private val identifierGenerator: IdentifierGenerator,
    private val buyPriceResolver: BuyPriceResolver,
    private val watchlistService: WatchlistService,
    private val tradingCalendar: TradingCalendar,
) : HoldingProvider {

    @Transactional
    override fun trade(
        userId: Long,
        instrumentId: String,
        amount: BigDecimal,
        time: OffsetDateTime,
        inputCurrency: String?,
        manualPrice: BigDecimal?,
    ): List<Holding> {
        if (amount.signum() == 0) {
            return emptyList()
        }
        val canonical = canonicalize(instrumentId)
        requireHoldable(canonical)
        requireTradingDay(canonical, time.toLocalDate())

        return if (amount.signum() > 0) {
            listOf(executeBuy(userId, canonical, amount, time, inputCurrency, manualPrice))
        } else {
            executeSell(userId, canonical, amount.abs(), time, manualPrice)
        }
    }

    @Transactional
    override fun remove(userId: Long, instrumentId: String) {
        val canonical = canonicalize(instrumentId)
        val lots = holdingRepository.findActiveLotsByUserAndSymbol(userId, canonical)
        if (lots.isEmpty()) {
            throw StoxioException(PortfolioErrorCode.ERROR_HOLDING_NOT_FOUND)
        }
        holdingRepository.deleteAll(lots)
    }

    override fun listHoldings(userId: Long): List<Holding> =
        holdingRepository.findByUser(userId).map { it.toHolding() }

    private fun executeBuy(
        userId: Long,
        canonical: String,
        amount: BigDecimal,
        buyTime: OffsetDateTime,
        inputCurrency: String?,
        manualPrice: BigDecimal?,
    ): Holding {
        val buyDate = buyTime.toLocalDate()
        val nativeUnitPrice = buyPriceResolver.resolve(canonical, buyTime, manualPrice)
            ?: throw StoxioException(PortfolioErrorCode.ERROR_PRICE_UNAVAILABLE)
        if (nativeUnitPrice <= BigDecimal.ZERO) {
            throw StoxioException(PortfolioErrorCode.ERROR_PRICE_UNAVAILABLE)
        }

        val nativeCurrency = nativeCurrencyOf(canonical)
        val entered = inputCurrency?.uppercase() ?: nativeCurrency
        val fxRate = resolveFxRate(entered, nativeCurrency, buyDate)
        val nativeAmount = amount.multiply(fxRate)
        val quantity = nativeAmount.divide(nativeUnitPrice, QUANTITY_SCALE, RoundingMode.HALF_UP)

        val lot = HoldingEntity().apply {
            id = identifierGenerator.nextId()
            this.userId = userId
            this.symbol = canonical
            this.quantity = quantity
            this.costPrice = nativeUnitPrice
            this.currency = nativeCurrency
            this.buyDate = buyDate
        }
        holdingRepository.save(lot)

        val tx = TransactionRecordEntity().apply {
            id = identifierGenerator.nextId()
            this.userId = userId
            this.symbol = canonical
            txType = TransactionType.BUY
            this.quantity = quantity
            price = nativeUnitPrice
            currency = entered
            this.fxRate = fxRate
            txDate = buyDate
        }
        transactionRepository.save(tx)

        // A held instrument must be collected on schedule even if the user never added it to a
        // watchlist, so mark it watched in the market catalog. The market module cannot read
        // holdings (it does not depend on portfolio), so the dependency runs this way instead.
        ensureCollected(canonical)

        return lot.toHolding()
    }

    /**
     * Marks [canonical] as watched in the market catalog so the scheduler collects it. Best effort:
     * a failure here must not roll back the trade, and the display name is taken from the latest
     * quote when available, falling back to the bare code.
     */
    private fun ensureCollected(canonical: String) {
        runCatching {
            val id = InstrumentId.parse(canonical)
            val name = marketQuery.latestQuote(canonical)?.name?.takeIf { it.isNotBlank() } ?: id.code
            watchlistService.markWatched(canonical, id.type, name)
        }
    }

    private fun executeSell(
        userId: Long,
        canonical: String,
        amount: BigDecimal,
        sellTime: OffsetDateTime,
        manualPrice: BigDecimal?,
    ): List<Holding> {
        val lots = holdingRepository.findActiveLotsByUserAndSymbol(userId, canonical)
        if (lots.isEmpty()) {
            throw StoxioException(PortfolioErrorCode.ERROR_HOLDING_NOT_FOUND)
        }

        val sellPrice = buyPriceResolver.resolve(canonical, sellTime, manualPrice)
            ?: throw StoxioException(PortfolioErrorCode.ERROR_PRICE_UNAVAILABLE)
        if (sellPrice <= BigDecimal.ZERO) {
            throw StoxioException(PortfolioErrorCode.ERROR_PRICE_UNAVAILABLE)
        }

        val quantity = amount.divide(sellPrice, QUANTITY_SCALE, RoundingMode.HALF_UP)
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

        val nativeCurrency = lots.first().currency
        val tx = TransactionRecordEntity().apply {
            id = identifierGenerator.nextId()
            this.userId = userId
            this.symbol = canonical
            txType = TransactionType.SELL
            this.quantity = quantity
            price = sellPrice
            currency = nativeCurrency
            fxRate = BigDecimal.ONE
            txDate = sellTime.toLocalDate()
        }
        transactionRepository.save(tx)

        return affected.map { it.toHolding() }
    }

    private fun canonicalize(symbol: String): String {
        return runCatching {
            InstrumentId.parse(symbol).canonical
        }.getOrDefault(symbol)
    }

    private fun requireHoldable(canonical: String) {
        val type = runCatching { InstrumentId.parse(canonical).type }.getOrNull() ?: return
        if (!HoldablePolicy.isHoldable(type)) {
            throw StoxioException(PortfolioErrorCode.ERROR_INSTRUMENT_NOT_HOLDABLE)
        }
    }

    /**
     * Rejects a trade dated on a non-trading day for the instrument's market. Holdings can only move
     * on a session, so a buy or sell stamped on a weekend or holiday has no price and must be blocked.
     * An unparseable id skips the check rather than failing on an unknown market.
     */
    private fun requireTradingDay(canonical: String, date: LocalDate) {
        val type = runCatching { InstrumentId.parse(canonical).type }.getOrNull() ?: return
        if (!tradingCalendar.isTradingDay(type, date)) {
            throw StoxioException(PortfolioErrorCode.ERROR_NOT_TRADING_DAY)
        }
    }

    private fun nativeCurrencyOf(symbol: String): String {
        return marketQuery.latestQuote(symbol)?.last?.currency?.uppercase() ?: DEFAULT_CURRENCY
    }

    private fun resolveFxRate(from: String, to: String, date: LocalDate): BigDecimal {
        if (from.equals(to, ignoreCase = true)) {
            return BigDecimal.ONE
        }
        return exchangeRateProvider.rateOnDate(from, to, date) ?: BigDecimal.ONE
    }

    companion object {
        private const val DEFAULT_CURRENCY = "CNY"
        // Fractional units are allowed because a fixed money amount rarely buys a whole number of
        // shares; four places matches the holding table's quantity precision.
        private const val QUANTITY_SCALE = 4
    }
}
