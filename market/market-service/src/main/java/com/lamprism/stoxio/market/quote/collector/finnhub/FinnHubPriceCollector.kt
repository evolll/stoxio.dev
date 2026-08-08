package com.lamprism.stoxio.market.quote.collector.finnhub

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
import com.lamprism.stoxio.market.upstream.finnhub.FinnHubClient
import com.lamprism.stoxio.network.health.SourceRequestPermit
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Collects US stock quotes from FinnHub as a configured overseas fallback.
 *
 * FinnHub gives native USD realtime quotes, but requires an API key. It is ordered after the keyless
 * Tencent/Sina/Yahoo path and before EastMoney, so an unconfigured deployment still has free sources.
 *
 * Candles are intentionally not served here: FinnHub's candle endpoint became premium and returns
 * 403 on the free tier, so [supportsCandles] is always false and historical bars are left to the
 * keyless overseas collectors. The collector also stands down entirely when no API key is configured
 * or the overseas master switch is off, so an unconfigured deployment simply skips it without error.
 *
 * @author RollW
 */
@Service
@Order(8)
class FinnHubPriceCollector(
    private val client: FinnHubClient,
    objectMapper: ObjectMapper,
    private val healthMonitor: MarketSourceHealth,
    private val configProvider: ConfigProvider,
) : PriceDataCollector {

    private val parser = FinnHubQuoteParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return id.type == InstrumentType.STOCK &&
                id.region == Region.US &&
                isEnabled() &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return false
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val apiKey = apiKey() ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getQuote(id.code, apiKey, permit.requestContext)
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
        }
        if (result == null) {
            fail(permit)
        }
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
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED] &&
                !apiKey().isNullOrBlank()
    }

    private fun apiKey(): String? {
        return configProvider[MarketSourceConfigKeys.FINNHUB_API_KEY, MarketSourceConfigKeys.DEFAULT_BLANK]
            .takeIf { it.isNotBlank() }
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
        private const val SOURCE_NAME = "finnhub"
    }
}
