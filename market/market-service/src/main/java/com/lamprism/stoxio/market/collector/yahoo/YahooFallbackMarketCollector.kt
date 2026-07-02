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
 * Low-priority Yahoo Finance fallback for mainland/Hong Kong stocks and exchange-traded funds.
 *
 * @author RollW
 */
@Service
@Order(70)
class YahooFallbackMarketCollector(
    private val client: YahooMarketClient,
    private val parser: YahooChartParser,
    private val healthMonitor: SourceHealthMonitor,
    private val configProvider: ConfigProvider,
    private val clock: Clock,
) : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return supports(type, region) && isEnabled()
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return supports(type, region) && isEnabled()
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        val body = client.getChart(symbolOf(id), INTERVAL_DAILY, RANGE_QUOTE) ?: fail()
        val quote = parser.parseQuote(id.canonical, body) ?: fail()
        healthMonitor.recordSuccess(SOURCE_NAME)
        return quote
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate?,
        endDate: LocalDate?,
    ): List<Candle> {
        val body = client.getChart(symbolOf(id), intervalFor(period), rangeFor(startDate)) ?: fail()
        val candles = parser.parseCandles(body, period)
        healthMonitor.recordSuccess(SOURCE_NAME)
        if (startDate == null && endDate == null) {
            return candles
        }
        return candles.filter { candle ->
            (startDate == null || !candle.date.isBefore(startDate)) &&
                    (endDate == null || !candle.date.isAfter(endDate))
        }
    }

    private fun symbolOf(id: InstrumentId): String {
        return YahooFallbackSymbolFormat.format(id.code, id.region)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    private fun supports(type: InstrumentType, region: Region): Boolean {
        return (type == InstrumentType.STOCK || type == InstrumentType.ETF) &&
                region in SUPPORTED_REGIONS &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    private fun fail(): Nothing {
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

    companion object {
        private const val SOURCE_NAME = "yahoo-fallback"
        private const val INTERVAL_DAILY = "1d"
        private const val RANGE_QUOTE = "5d"
        private const val RANGE_DEFAULT = "2y"
        private val SUPPORTED_REGIONS = setOf(Region.CN, Region.HK)
    }
}
