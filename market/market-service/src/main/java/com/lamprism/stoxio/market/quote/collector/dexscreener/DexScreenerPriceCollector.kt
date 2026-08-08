package com.lamprism.stoxio.market.quote.collector.dexscreener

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
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Last-resort crypto quote fallback backed by DEX Screener's blockchain-indexed pair data.
 *
 * DEX Screener does not expose a stable public OHLC endpoint in the API used here, so this collector
 * advertises quotes only. Existing Yahoo and CoinGecko collectors remain responsible for candles.
 *
 * @author RollW
 */
@Service
@Order(58)
class DexScreenerPriceCollector(
    private val client: DexScreenerClient,
    objectMapper: ObjectMapper,
    private val healthMonitor: MarketSourceHealth,
    private val configProvider: ConfigProvider,
) : PriceDataCollector {

    private val parser = DexScreenerQuoteParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return id.type == InstrumentType.CRYPTO &&
                DexScreenerSymbolFormat.query(id.code).isNotBlank() &&
                isEnabled() &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return false
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val query = DexScreenerSymbolFormat.query(id.code)
        if (query.isBlank()) {
            return unavailable()
        }
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.searchPairs(query, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        val quote = runCatching {
            parser.parseQuote(id.code, body)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        healthMonitor.recordSuccess(permit)
        return quote
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        return unavailable()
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
        private const val SOURCE_NAME = "dexscreener"
    }
}
