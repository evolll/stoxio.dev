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
import com.lamprism.stoxio.market.config.SourceHealthMonitor
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Low-priority Yahoo Finance fallback for mainland/Hong Kong stocks and exchange-traded funds.
 *
 * @author RollW
 */
@Service
@Order(70)
class YahooFallbackPriceCollector(
    private val client: YahooMarketClient,
    objectMapper: ObjectMapper,
    private val healthMonitor: SourceHealthMonitor,
    private val configProvider: ConfigProvider,
    private val clock: Clock,
) : PriceDataCollector {

    private val parser = YahooChartParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return supports(id.type, id.region) && isEnabled()
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return supports(id.type, id.region) &&
                adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED &&
                isEnabled()
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val body = client.getChart(symbolOf(id), INTERVAL_DAILY, RANGE_QUOTE) ?: fail()
        val quote = parser.parseQuote(id.canonical, body) ?: fail()
        healthMonitor.recordSuccess(SOURCE_NAME)
        return quote
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        val body = client.getChart(symbolOf(id), intervalFor(period), rangeFor(startDate)) ?: fail()
        val candles = parser.parseCandles(body, period)
        healthMonitor.recordSuccess(SOURCE_NAME)
        return candles.filter { candle ->
            !candle.date.isBefore(startDate) && !candle.date.isAfter(endDate)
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

    companion object {
        private const val SOURCE_NAME = "yahoo-fallback"
        private const val INTERVAL_DAILY = "1d"
        private const val RANGE_QUOTE = "5d"
        private val SUPPORTED_REGIONS = setOf(Region.CN, Region.HK)
    }
}
