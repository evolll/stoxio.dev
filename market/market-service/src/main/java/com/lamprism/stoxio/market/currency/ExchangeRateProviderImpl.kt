package com.lamprism.stoxio.market.currency

import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import org.apache.commons.lang3.Strings
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Default exchange-rate provider backed by forex instruments in the market data layer.
 *
 * A forex pair's price is its rate, so the latest rate reads the pair's latest quote and a
 * historical rate reads its closing price on the date. A direct pair is used when one exists
 * (inverting the stored rate when the direction is reversed); otherwise the rate is triangulated
 * through USD. Latest rates are cached briefly so a portfolio rollup that converts many positions
 * does not hit the quote store once per position.
 *
 * @author RollW
 */
@Service
class ExchangeRateProviderImpl(
    private val marketQuery: MarketQuery,
) : ExchangeRateProvider {

    private val latestRateCache = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(LATEST_CACHE_MINUTES))
        .maximumSize(CACHE_MAX_SIZE)
        .build<String, BigDecimal>()

    private val datedRateCache = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(DATED_CACHE_HOURS))
        .maximumSize(CACHE_MAX_SIZE)
        .build<String, BigDecimal>()

    private val failureCache = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(FAILURE_CACHE_MINUTES))
        .maximumSize(CACHE_MAX_SIZE)
        .build<String, Boolean>()

    override fun latestRate(from: String, to: String): BigDecimal {
        return lookupLatestRate(from, to) ?: unavailable(from, to, null)
    }

    private fun lookupLatestRate(from: String, to: String): BigDecimal? {
        if (Strings.CI.equals(from, to)) {
            return BigDecimal.ONE
        }
        val key = "$from:$to"
        latestRateCache.getIfPresent(key)?.let { return it }
        if (failureCache.getIfPresent(key) != null) {
            return null
        }
        val rate = computeLatestRate(from, to)
        if (rate != null) {
            latestRateCache.put(key, rate)
        } else {
            failureCache.put(key, true)
        }
        return rate
    }

    override fun rateOnDate(from: String, to: String, date: LocalDate): BigDecimal {
        return lookupRateOnDate(from, to, date) ?: unavailable(from, to, date)
    }

    private fun lookupRateOnDate(from: String, to: String, date: LocalDate): BigDecimal? {
        if (Strings.CI.equals(from, to)) {
            return BigDecimal.ONE
        }
        val key = "$from:$to:$date"
        return datedRateCache.get(key) { computeRateOnDate(from, to, date) }
    }

    override fun convert(from: Money, toCurrency: String, time: OffsetDateTime?): Money {
        if (from.currency.equals(toCurrency, ignoreCase = true)) {
            return Money.of(from.amount, toCurrency)
        }
        val rate = if (time == null) {
            latestRate(from.currency, toCurrency)
        } else {
            rateOnDate(from.currency, toCurrency, time.toLocalDate())
        }
        return Money.of(from.amount.multiply(rate), toCurrency)
    }

    override fun sum(values: List<Money>, toCurrency: String): Money {
        var total = BigDecimal.ZERO
        for (value in values) {
            total = total.add(convert(value, toCurrency).amount)
        }
        return Money.of(total, toCurrency)
    }

    private fun computeLatestRate(from: String, to: String): BigDecimal? {
        val direct = directLatestRate(from, to)
        if (direct != null) {
            return direct
        }
        // Triangulate through USD when no direct pair is published for the requested currencies.
        val fromUsd = directLatestRate(from, USD)
        val usdTo = directLatestRate(USD, to)
        if (fromUsd == null || usdTo == null) {
            logger.warn("No exchange rate available for {} to {}", from, to)
            return null
        }
        return fromUsd.multiply(usdTo)
    }

    private fun computeRateOnDate(from: String, to: String, date: LocalDate): BigDecimal? {
        val direct = directRateOnDate(from, to, date)
        if (direct != null) {
            return direct
        }
        val fromUsd = directRateOnDate(from, USD, date)
        val usdTo = directRateOnDate(USD, to, date)
        if (fromUsd == null || usdTo == null) {
            logger.warn("No exchange rate available for {} to {} on {}", from, to, date)
            return null
        }
        return fromUsd.multiply(usdTo)
    }

    private fun directLatestRate(from: String, to: String): BigDecimal? {
        val pair = CurrencyPairResolver.directPair(from, to) ?: return null
        val id = idOf(pair.code)
        val quote = runCatching { marketQuery.quote(id) }.getOrNull()
        if (quote != null && quote.last.amount.signum() != 0) {
            return orient(quote.last.amount, pair.invert)
        }
        val recentCandles = recentCandles(id)
        val lastCandle = recentCandles.lastOrNull()
        if (lastCandle != null && lastCandle.close.amount.signum() != 0) {
            return orient(lastCandle.close.amount, pair.invert)
        }
        return null
    }

    private fun directRateOnDate(from: String, to: String, date: LocalDate): BigDecimal? {
        val pair = CurrencyPairResolver.directPair(from, to) ?: return null
        val close = runCatching { marketQuery.quote(idOf(pair.code), date).last.amount }.getOrNull()
            ?: return null
        if (close.signum() == 0) {
            return null
        }
        return orient(close, pair.invert)
    }

    private fun recentCandles(id: InstrumentId) =
        runCatching {
            val endDate = LocalDate.now()
            val startDate = endDate.minusDays(STALE_FALLBACK_DAYS)
            marketQuery.candles(
                id,
                CandlePeriod.DAILY,
                startDate,
                endDate,
                CandleAdjustmentBasis.FORWARD_ADJUSTED,
            )
        }.getOrDefault(emptyList())

    /**
     * Returns the rate in the requested direction, inverting the stored pair price when needed.
     */
    private fun orient(rate: BigDecimal, invert: Boolean): BigDecimal {
        if (invert) {
            return BigDecimal.ONE.divide(rate, MATH_CONTEXT)
        }
        return rate
    }

    private fun idOf(forexCode: String): InstrumentId {
        return InstrumentId.of(InstrumentType.CURRENCY, Region.GLOBAL, forexCode)
    }

    private fun unavailable(from: String, to: String, date: LocalDate?): Nothing {
        if (date == null) {
            logger.warn("No exchange rate available for {} to {}", from, to)
        } else {
            logger.warn("No exchange rate available for {} to {} on {}", from, to, date)
        }
        throw StoxioException(MarketErrorCode.ERROR_MARKET_DATA_NOT_FOUND)
    }

    companion object {
        private val logger = LoggerFactory.getLogger(ExchangeRateProviderImpl::class.java)
        private const val USD = "USD"
        private const val LATEST_CACHE_MINUTES = 10L
        private const val DATED_CACHE_HOURS = 12L
        private const val FAILURE_CACHE_MINUTES = 30L
        private const val STALE_FALLBACK_DAYS = 7L
        private const val CACHE_MAX_SIZE = 10_000L
        private val MATH_CONTEXT = MathContext(12, RoundingMode.HALF_UP)
    }
}
