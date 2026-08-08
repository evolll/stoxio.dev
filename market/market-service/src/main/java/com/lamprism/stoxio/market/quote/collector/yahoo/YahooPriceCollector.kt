package com.lamprism.stoxio.market.quote.collector.yahoo

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.network.health.SourceRequestPermit
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Collects quotes and candles from Yahoo Finance for the instrument types the domestic sources serve
 * weakly or not at all: US stocks, US ETFs and cryptocurrencies.
 *
 * Yahoo is keyless, so it is gated only by the overseas master switch and its own health. It is the
 * native candle source for [InstrumentType.CRYPTO] (which previously had no collector at all) and
 * sits ahead of EastMoney for US stocks so a US ticker prefers native USD data. A single chart
 * request yields both the snapshot and the OHLCV series, so quotes and candles share one upstream
 * call shape.
 *
 * Indices are deliberately excluded: A-share indices dominate that type and are served fastest by
 * EastMoney, while overseas indices are already covered through EastMoney's international mapping.
 * Claiming INDEX here would put a failing Yahoo round-trip in front of the hot A-share index path.
 *
 * @author RollW
 */
@Service
@Order(7)
class YahooPriceCollector(
    private val client: YahooMarketClient,
    objectMapper: ObjectMapper,
    private val healthMonitor: MarketSourceHealth,
    private val configProvider: ConfigProvider,
    private val clock: Clock,
) : PriceDataCollector {

    private val parser = YahooChartParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return supported(id.type, id.region) && isEnabled() && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return supported(id.type, id.region) &&
                adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED &&
                isEnabled() &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    /**
     * The instrument shapes Yahoo serves: US stocks and ETFs (native USD data) and crypto. A-share
     * indices and other domestic instruments are deliberately left to the domestic sources.
     */
    private fun supported(type: InstrumentType, region: Region): Boolean {
        return type == InstrumentType.CRYPTO ||
                (type == InstrumentType.ETF && region == Region.US) ||
                (type == InstrumentType.STOCK && region == Region.US)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val symbol = yahooSymbol(id)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getChart(symbol, INTERVAL_DAILY, RANGE_QUOTE, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        if (body == null) {
            fail(permit)
        }
        val result = runCatching {
            parser.parseQuote(id.code, body)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        healthMonitor.recordSuccess(permit)
        return result
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        val symbol = yahooSymbol(id)
        val interval = intervalFor(period)
        val range = rangeFor(startDate)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getChart(symbol, interval, range, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        if (body == null) {
            fail(permit)
        }
        val candles = runCatching {
            parser.parseCandles(body, period)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        healthMonitor.recordSuccess(permit)
        return candles.filter { candle ->
            !candle.date.isBefore(startDate) && !candle.date.isAfter(endDate)
        }
    }

    private fun yahooSymbol(id: InstrumentId): String {
        return YahooSymbolFormat.format(id.code, id.type, id.region)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    private fun fail(permit: SourceRequestPermit): Nothing {
        healthMonitor.recordFailure(permit)
        return unavailable()
    }

    private fun fail(permit: SourceRequestPermit, cause: Throwable): Nothing {
        healthMonitor.recordFailure(permit)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
    }

    private fun unavailable(): Nothing {
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    private fun intervalFor(period: CandlePeriod): String = when (period) {
        CandlePeriod.MIN_1 -> "1m"
        CandlePeriod.MIN_5 -> "5m"
        CandlePeriod.MIN_15 -> "15m"
        CandlePeriod.MIN_30 -> "30m"
        CandlePeriod.MIN_60 -> "60m"
        CandlePeriod.DAILY -> INTERVAL_DAILY
        CandlePeriod.WEEKLY -> "1wk"
        CandlePeriod.MONTHLY -> "1mo"
    }

    /**
     * Yahoo windows the chart by a coarse range token rather than explicit dates. The token is chosen
     * to comfortably cover the requested start so the result can be trimmed to the exact range by the
     * caller.
     */
    private fun rangeFor(startDate: LocalDate): String {
        val days = java.time.temporal.ChronoUnit.DAYS.between(startDate, LocalDate.now(clock.withZone(ZoneOffset.UTC)))
        return when {
            days <= 5 -> "5d"
            days <= 30 -> "1mo"
            days <= 90 -> "3mo"
            days <= 180 -> "6mo"
            days <= 365 -> "1y"
            days <= 365 * 2 -> "2y"
            days <= 365 * 5 -> "5y"
            days <= 365 * 10 -> "10y"
            else -> "max"
        }
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    companion object {
        private const val SOURCE_NAME = "yahoo"
        private const val INTERVAL_DAILY = "1d"
        private const val RANGE_QUOTE = "5d"
    }
}
