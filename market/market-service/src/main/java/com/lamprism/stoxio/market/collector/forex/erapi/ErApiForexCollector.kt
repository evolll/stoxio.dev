package com.lamprism.stoxio.market.collector.forex.erapi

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
import com.lamprism.stoxio.market.collector.forex.ForexPair
import com.lamprism.stoxio.market.collector.forex.ForexPairParser
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Low-priority currency quote fallback backed by open.er-api.com.
 *
 * @author RollW
 */
@Service
@Order(35)
class ErApiForexCollector(
    private val client: ErApiForexClient,
    private val pairParser: ForexPairParser,
    private val objectMapper: ObjectMapper,
    private val healthMonitor: SourceHealthMonitor,
    private val configProvider: ConfigProvider,
) : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return type == InstrumentType.CURRENCY &&
                region == Region.GLOBAL &&
                isEnabled() &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return false
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        val pair = pairParser.parse(id.code) ?: fail()
        val body = client.getLatest(pair.base) ?: fail()
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: fail()
        if (root.path("result").asString("") != SUCCESS) {
            fail()
        }
        val rate = decimalOf(root.path("rates").path(pair.quote)) ?: fail()
        val timestamp = root.path("time_last_update_unix").asLong(0L)
            .takeIf { it > 0L }
            ?.let { Instant.ofEpochSecond(it) }
            ?: Instant.now()
        healthMonitor.recordSuccess(SOURCE_NAME)
        return CollectedQuote(
            quote = Quote(
                instrumentId = id.canonical,
                last = Money.of(rate, pair.quote),
                changePercent = 0.0,
                timestamp = timestamp,
            ),
            name = nameOf(pair),
        )
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate?,
        endDate: LocalDate?,
    ): List<Candle> {
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    private fun nameOf(pair: ForexPair): String {
        return "${pair.base}/${pair.quote}"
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

    private fun fail(): Nothing {
        healthMonitor.recordFailure(SOURCE_NAME)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val SOURCE_NAME = "open-er-api"
        private const val SUCCESS = "success"
    }
}
