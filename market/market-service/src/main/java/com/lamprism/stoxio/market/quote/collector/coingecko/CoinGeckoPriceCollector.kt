package com.lamprism.stoxio.market.quote.collector.coingecko

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.config.SourceHealthMonitor
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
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
class CoinGeckoPriceCollector(
    private val client: CoinGeckoClient,
    private val objectMapper: ObjectMapper,
    private val healthMonitor: SourceHealthMonitor,
    private val configProvider: ConfigProvider,
    private val clock: Clock,
) : PriceDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return id.type == InstrumentType.CRYPTO && isEnabled() && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return id.type == InstrumentType.CRYPTO &&
                adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED &&
                isEnabled() &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val coinId = CoinGeckoSymbolFormat.coinId(id.code)
        val body = client.getSimplePrice(coinId) ?: fail()
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: fail()
        val node = root.path(coinId)
        val last = node.path("usd").asDouble(0.0)
        if (last == 0.0) {
            fail()
        }
        healthMonitor.recordSuccess(SOURCE_NAME)
        return Quote(
            instrumentId = id.code,
            last = Money.of(last, USD),
            changePercent = node.path("usd_24h_change").asDouble(0.0),
            timestamp = Instant.now(),
        )
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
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
        return candles.filter { candle ->
            !candle.date.isBefore(startDate) && !candle.date.isAfter(endDate)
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

    private fun daysFor(startDate: LocalDate): Int {
        val days =
            java.time.temporal.ChronoUnit.DAYS.between(startDate, LocalDate.now(clock.withZone(ZoneOffset.UTC))).toInt()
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
        private const val OHLC_FIELDS = 5
    }
}
