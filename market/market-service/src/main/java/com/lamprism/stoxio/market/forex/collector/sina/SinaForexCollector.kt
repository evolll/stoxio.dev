package com.lamprism.stoxio.market.forex.collector.sina

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.config.SourceHealthMonitor
import com.lamprism.stoxio.market.forex.collector.ForexPairParser
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Sina Finance forex collector for realtime quotes and minute K-lines.
 *
 * @author RollW
 */
@Service
@Order(9)
class SinaForexCollector(
    private val client: SinaForexClient,
    objectMapper: ObjectMapper,
    private val healthMonitor: SourceHealthMonitor,
) : PriceDataCollector {

    private val parser = SinaForexParser(objectMapper)
    private val pairParser = ForexPairParser()

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return id.type == InstrumentType.CURRENCY && id.region == Region.GLOBAL && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return id.type == InstrumentType.CURRENCY &&
                id.region == Region.GLOBAL &&
                adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val symbol = formatSymbol(id)
        val currency = quoteCurrencyOf(id.code)
        val body = runCatching {
            client.getQuote(symbol)
        }.onSuccess {
            healthMonitor.recordSuccess(SOURCE_NAME)
        }.getOrElse { cause ->
            healthMonitor.recordFailure(SOURCE_NAME)
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
        }
        return parser.parseQuote(id.code, body, currency)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        val scale = periodToScale(period) ?: return emptyList()
        val symbol = formatSymbol(id)
        val currency = quoteCurrencyOf(id.code)
        val body = runCatching {
            client.getMinuteKline(symbol, scale, MINUTE_KLINE_LIMIT)
        }.onSuccess {
            healthMonitor.recordSuccess(SOURCE_NAME)
        }.getOrElse { cause ->
            healthMonitor.recordFailure(SOURCE_NAME)
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
        }
        val candles = parser.parseMinuteKline(body, currency, period)
        return candles.filter { candle ->
            !candle.date.isBefore(startDate) && !candle.date.isAfter(endDate)
        }
    }

    private fun formatSymbol(id: InstrumentId): String {
        return SinaForexSymbolFormat.format(id.code)
            ?: throw StoxioException(MarketErrorCode.ERROR_INSTRUMENT_NOT_FOUND)
    }

    private fun quoteCurrencyOf(code: String): String {
        return pairParser.parse(code)?.quote ?: code.uppercase()
    }

    private fun periodToScale(period: CandlePeriod): Int? = when (period) {
        CandlePeriod.MIN_1 -> 1
        CandlePeriod.MIN_5 -> 5
        CandlePeriod.MIN_15 -> 15
        CandlePeriod.MIN_30 -> 30
        CandlePeriod.MIN_60 -> 60
        else -> null
    }

    companion object {
        private const val SOURCE_NAME = "sina-forex"
        private const val MINUTE_KLINE_LIMIT = 300
    }
}
