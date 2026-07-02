package com.lamprism.stoxio.market.collector.coingecko

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Quote
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.collector.MarketSourceConfigKeys
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Low-priority crypto collector backed by CoinGecko's public API.
 *
 * @author RollW
 */
@Service
@Order(55)
class CoinGeckoMarketCollector(
    private val client: CoinGeckoClient,
    private val objectMapper: ObjectMapper,
    private val healthMonitor: SourceHealthMonitor,
    private val configProvider: ConfigProvider,
    private val clock: Clock,
) : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return type == InstrumentType.CRYPTO && isEnabled() && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return type == InstrumentType.CRYPTO && isEnabled() && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        val coinId = CoinGeckoSymbolFormat.coinId(id.code)
        val body = client.getSimplePrice(coinId) ?: fail()
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: fail()
        val node = root.path(coinId)
        val last = node.path("usd").asDouble(0.0)
        if (last == 0.0) {
            fail()
        }
        healthMonitor.recordSuccess(SOURCE_NAME)
        return CollectedQuote(
            quote = Quote(
                instrumentId = id.code,
                last = Money.of(last, USD),
                changePercent = node.path("usd_24h_change").asDouble(0.0),
                timestamp = Instant.now(),
            ),
            name = id.code.uppercase(),
        )
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate?,
        endDate: LocalDate?,
    ): List<Candle> {
        if (period != CandlePeriod.DAILY) {
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        }
        val body = client.getOhlc(CoinGeckoSymbolFormat.coinId(id.code), daysFor(startDate)) ?: fail()
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: fail()
        if (!root.isArray) {
            fail()
        }
        healthMonitor.recordSuccess(SOURCE_NAME)
        val candles = root.mapNotNull { node -> parseCandle(node) }
        if (startDate == null && endDate == null) {
            return candles
        }
        return candles.filter { candle ->
            (startDate == null || !candle.date.isBefore(startDate)) &&
                    (endDate == null || !candle.date.isAfter(endDate))
        }
    }

    private fun parseCandle(node: JsonNode): Candle? {
        if (!node.isArray || node.size() < OHLC_FIELDS) {
            return null
        }
        val close = node[4].asDouble(0.0)
        if (close == 0.0) {
            return null
        }
        return Candle(
            date = Instant.ofEpochMilli(node[0].asLong(0L)).atZone(ZoneOffset.UTC).toLocalDate(),
            open = Money.of(node[1].asDouble(close), USD),
            high = Money.of(node[2].asDouble(close), USD),
            low = Money.of(node[3].asDouble(close), USD),
            close = Money.of(close, USD),
            volume = 0L,
        )
    }

    private fun daysFor(startDate: LocalDate?): Int {
        if (startDate == null) {
            return DEFAULT_DAYS
        }
        val days = java.time.temporal.ChronoUnit.DAYS.between(startDate, LocalDate.now(clock.withZone(ZoneOffset.UTC))).toInt()
        return when {
            days <= 1 -> 1
            days <= 7 -> 7
            days <= 14 -> 14
            days <= 30 -> 30
            days <= 90 -> 90
            days <= 180 -> 180
            else -> 365
        }
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    private fun fail(): Nothing {
        healthMonitor.recordFailure(SOURCE_NAME)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val SOURCE_NAME = "coingecko"
        private const val USD = "USD"
        private const val DEFAULT_DAYS = 30
        private const val OHLC_FIELDS = 5
    }
}
