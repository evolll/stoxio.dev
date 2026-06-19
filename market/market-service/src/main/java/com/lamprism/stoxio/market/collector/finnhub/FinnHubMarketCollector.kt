package com.lamprism.stoxio.market.collector.finnhub

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.collector.MarketSourceConfigKeys
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Collects US stock quotes from FinnHub, the highest-priority source for US stocks.
 *
 * FinnHub gives native USD realtime quotes, which is cleaner and timelier than routing US tickers
 * through the Chinese EastMoney/Tencent path. It is ordered ahead of EastMoney so a US quote prefers
 * the native source and falls through to the domestic sources only when FinnHub is disabled or
 * unhealthy.
 *
 * Candles are intentionally not served here: FinnHub's candle endpoint became premium and returns
 * 403 on the free tier, so [supportsCandles] is always false and historical bars are left to the
 * keyless overseas collectors. The collector also stands down entirely when no API key is configured
 * or the overseas master switch is off, so an unconfigured deployment simply skips it without error.
 *
 * @author RollW
 */
@Service
@Order(5)
class FinnHubMarketCollector(
    private val client: FinnHubClient,
    private val parser: FinnHubQuoteParser,
    private val healthMonitor: SourceHealthMonitor,
    private val configProvider: ConfigProvider,
    private val configKeys: MarketSourceConfigKeys,
) : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return type == InstrumentType.STOCK && region == Region.US && isEnabled() && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return false
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        val apiKey = apiKey() ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val body = client.getQuote(id.code, apiKey)
        if (body == null) {
            healthMonitor.recordFailure(SOURCE_NAME)
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        }
        val result = parser.parseQuote(id.code, body)
        if (result == null) {
            healthMonitor.recordFailure(SOURCE_NAME)
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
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
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    private fun isEnabled(): Boolean {
        return configProvider[configKeys.overseasEnabled, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED] &&
            !apiKey().isNullOrBlank()
    }

    private fun apiKey(): String? {
        return configProvider[configKeys.finnhubApiKey, MarketSourceConfigKeys.DEFAULT_BLANK]
            .takeIf { it.isNotBlank() }
    }

    companion object {
        private const val SOURCE_NAME = "finnhub"
    }
}
