package com.lamprism.stoxio.market.forex.collector.frankfurter

import com.lamprism.stoxio.common.Money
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
import com.lamprism.stoxio.market.forex.collector.ForexPairParser
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.network.health.SourceRequestPermit
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Daily currency fallback backed by Frankfurter exchange rates.
 *
 * @author RollW
 */
@Service
@Order(45)
class FrankfurterForexCollector(
    private val client: FrankfurterForexClient,
    private val objectMapper: ObjectMapper,
    private val healthMonitor: MarketSourceHealth,
    private val configProvider: ConfigProvider,
    private val clock: Clock,
) : PriceDataCollector {

    private val pairParser = ForexPairParser()

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return id.type == InstrumentType.CURRENCY &&
                id.region == Region.GLOBAL &&
                isEnabled() &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return id.type == InstrumentType.CURRENCY &&
                id.region == Region.GLOBAL &&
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
        val pair = pairParser.parse(id.code) ?: unavailable()
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getLatest(pair.base, pair.quote, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        val root = parseRoot(body, permit)
        val date = parseDate(root.path("date").asString("")) ?: todayUtc()
        val rate = decimalOf(root.path("rates").path(pair.quote)) ?: fail(permit)
        healthMonitor.recordSuccess(permit)
        return Quote(
            instrumentId = id.canonical,
            last = Money.of(rate, pair.quote),
            changePercent = 0.0,
            timestamp = date.atStartOfDay().toInstant(ZoneOffset.UTC),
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
        val pair = pairParser.parse(id.code) ?: unavailable()
        val end = endDate
        val start = startDate
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getHistory(pair.base, pair.quote, start, end, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        val root = parseRoot(body, permit)
        val rates = root.path("rates")
        if (!rates.isObject) {
            fail(permit)
        }
        val candles = ArrayList<Candle>()
        for ((dateText, value) in rates.properties()) {
            val date = parseDate(dateText) ?: continue
            val rate = decimalOf(value.path(pair.quote)) ?: continue
            val money = Money.of(rate, pair.quote)
            candles.add(
                Candle(
                    date = date,
                    open = money,
                    high = money,
                    low = money,
                    close = money,
                    volume = 0L,
                ),
            )
        }
        healthMonitor.recordSuccess(permit)
        return candles.sortedBy { it.date }
    }

    private fun parseRoot(body: ByteArray, permit: SourceRequestPermit): JsonNode {
        return runCatching { objectMapper.readTree(body) }.getOrNull() ?: fail(permit)
    }

    private fun parseDate(value: String): LocalDate? {
        return runCatching { LocalDate.parse(value) }.getOrNull()
    }

    private fun decimalOf(node: JsonNode): BigDecimal? {
        if (node.isNumber) {
            return node.decimalValue()
        }
        val raw = node.asString("").trim()
        if (raw.isEmpty()) {
            return null
        }
        return raw.toBigDecimalOrNull()
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    private fun todayUtc(): LocalDate {
        return LocalDate.now(clock.withZone(ZoneOffset.UTC))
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
        private const val SOURCE_NAME = "frankfurter"
        private const val DEFAULT_HISTORY_YEARS = 2L
    }
}
