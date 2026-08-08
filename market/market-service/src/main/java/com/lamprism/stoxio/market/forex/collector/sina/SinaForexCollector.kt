package com.lamprism.stoxio.market.forex.collector.sina

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.forex.collector.ForexPairParser
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.network.health.SourceRequestPermit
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
    private val healthMonitor: MarketSourceHealth,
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

    override fun supportsCandles(
        id: InstrumentId,
        period: CandlePeriod,
        adjustmentBasis: CandleAdjustmentBasis,
    ): Boolean {
        return period in SUPPORTED_CANDLE_PERIODS && supportsCandles(id, adjustmentBasis)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val symbol = formatSymbol(id)
        val currency = quoteCurrencyOf(id.code)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getQuote(symbol, permit.requestContext)
        }.getOrElse { cause ->
            healthMonitor.recordFailure(permit)
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
        }
        val quote = runCatching {
            parser.parseQuote(id.code, body, currency)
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
        val scale = periodToScale(period) ?: return emptyList()
        val symbol = formatSymbol(id)
        val currency = quoteCurrencyOf(id.code)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getMinuteKline(symbol, scale, MINUTE_KLINE_LIMIT, permit.requestContext)
        }.getOrElse { cause ->
            healthMonitor.recordFailure(permit)
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
        }
        val candles = runCatching {
            parser.parseMinuteKline(body, currency, period, MarketRegion.CONTINUOUS.zoneId)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        healthMonitor.recordSuccess(permit)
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
        private const val SOURCE_NAME = "sina-forex"
        private const val MINUTE_KLINE_LIMIT = 300
        private val SUPPORTED_CANDLE_PERIODS = setOf(
            CandlePeriod.MIN_1,
            CandlePeriod.MIN_5,
            CandlePeriod.MIN_15,
            CandlePeriod.MIN_30,
            CandlePeriod.MIN_60,
        )
    }
}
