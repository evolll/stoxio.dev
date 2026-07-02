package com.lamprism.stoxio.market.collector.yahoo

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.collector.MarketSourceConfigKeys
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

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
class YahooMarketCollector(
    private val client: YahooMarketClient,
    private val parser: YahooChartParser,
    private val healthMonitor: SourceHealthMonitor,
    private val configProvider: ConfigProvider,
    private val clock: Clock,
) : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return supported(type, region) && isEnabled() && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return supported(type, region) && isEnabled() && healthMonitor.isHealthy(SOURCE_NAME)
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

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        val symbol = yahooSymbol(id)
        val body = client.getChart(symbol, INTERVAL_DAILY, RANGE_QUOTE)
        if (body == null) {
            return failQuote()
        }
        val result = parser.parseQuote(id.code, body)
        if (result == null) {
            return failQuote()
        }
        healthMonitor.recordSuccess(SOURCE_NAME)
        return result
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate?,
        endDate: LocalDate?,
    ): List<Candle> {
        val symbol = yahooSymbol(id)
        val interval = intervalFor(period)
        val range = rangeFor(startDate)
        val body = client.getChart(symbol, interval, range)
        if (body == null) {
            healthMonitor.recordFailure(SOURCE_NAME)
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        }
        healthMonitor.recordSuccess(SOURCE_NAME)
        val candles = parser.parseCandles(body, period)
        if (startDate == null && endDate == null) {
            return candles
        }
        return candles.filter { candle ->
            (startDate == null || !candle.date.isBefore(startDate)) &&
                    (endDate == null || !candle.date.isAfter(endDate))
        }
    }

    private fun yahooSymbol(id: InstrumentId): String {
        return YahooSymbolFormat.format(id.code, id.type, id.region)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    private fun failQuote(): Nothing {
        healthMonitor.recordFailure(SOURCE_NAME)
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
     * caller; a null start asks for a long default window.
     */
    private fun rangeFor(startDate: LocalDate?): String {
        if (startDate == null) {
            return RANGE_DEFAULT
        }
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
        private const val RANGE_DEFAULT = "2y"
    }
}
