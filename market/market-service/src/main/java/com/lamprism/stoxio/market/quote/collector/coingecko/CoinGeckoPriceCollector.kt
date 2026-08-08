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
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.network.health.SourceRequestPermit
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
    private val healthMonitor: MarketSourceHealth,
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

    override fun supportsCandles(
        id: InstrumentId,
        period: CandlePeriod,
        adjustmentBasis: CandleAdjustmentBasis,
    ): Boolean {
        return period == CandlePeriod.DAILY && supportsCandles(id, adjustmentBasis)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val coinId = CoinGeckoSymbolFormat.coinId(id.code)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getSimplePrice(coinId, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        val root = runCatching {
            objectMapper.readTree(body)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        val node = root.path(coinId)
        val last = node.path("usd").asDouble(0.0)
        if (last == 0.0) {
            fail(permit)
        }
        healthMonitor.recordSuccess(permit)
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
        val coinId = CoinGeckoSymbolFormat.coinId(id.code)
        val days = daysFor(startDate)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getOhlc(coinId, days, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        val root = runCatching {
            objectMapper.readTree(body)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        if (!root.isArray) {
            fail(permit)
        }
        val candles = root.mapNotNull { node -> parseCandle(node) }
        healthMonitor.recordSuccess(permit)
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

    companion object {
        private const val SOURCE_NAME = "coingecko"
        private const val USD = "USD"
        private const val OHLC_FIELDS = 5
    }
}
