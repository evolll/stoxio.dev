package com.lamprism.stoxio.market.quote.collector.tencent

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.network.health.SourceRequestPermit
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Collects market data from Tencent Finance (qt.gtimg.cn / proxy.finance.qq.com).
 *
 * Supports A-shares, HK stocks, US stocks, and indices. Coverage is determined by whether
 * [TencentSymbolFormat] can produce a valid symbol for the instrument.
 *
 * @author RollW
 */
@Service
@Order(5)
class TencentPriceCollector(
    private val quoteClient: TencentQuoteClient,
    private val klineClient: TencentKlineClient,
    objectMapper: ObjectMapper,
    private val healthMonitor: MarketSourceHealth,
) : PriceDataCollector {

    private val quoteParser = TencentQuoteParser()
    private val klineParser = TencentResponseParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return supports(id.type, id.region) && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return supports(id.type, id.region) &&
                adjustmentBasis in SUPPORTED_CANDLE_BASES &&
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
        val tencentSymbol = TencentSymbolFormat.format(id.code, id.type, id.region)
        val currency = InstrumentCurrency.of(id.type, id.region)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            quoteClient.getQuote(tencentSymbol, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        val quote = runCatching {
            quoteParser.parseQuote(id.code, body, currency)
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
        if (period != CandlePeriod.DAILY) {
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        }
        val tencentSymbol = TencentSymbolFormat.format(id.code, id.type, id.region)
        val currency = InstrumentCurrency.of(id.type, id.region)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            klineClient.getDailyKline(
                tencentSymbol,
                adjustmentBasis,
                dailyLimit(startDate, endDate),
                permit.requestContext,
            )
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        val candles = runCatching {
            klineParser.parseDailyKline(body, tencentSymbol, currency, adjustmentBasis)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        healthMonitor.recordSuccess(permit)
        return candles.filter { candle ->
            !candle.date.isBefore(startDate) && !candle.date.isAfter(endDate)
        }
    }

    private fun supports(type: InstrumentType, region: Region): Boolean {
        return when (type) {
            InstrumentType.STOCK -> region != Region.GLOBAL
            InstrumentType.INDEX -> true
            InstrumentType.ETF -> region == Region.CN || region == Region.HK || region == Region.US
            InstrumentType.BOND -> region == Region.CN
            else -> false
        }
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

    private fun dailyLimit(startDate: LocalDate, endDate: LocalDate): Int {
        val requestedDays = ChronoUnit.DAYS.between(startDate, endDate) + 1L
        return requestedDays.coerceIn(DAILY_LIMIT.toLong(), MAX_DAILY_LIMIT.toLong()).toInt()
    }

    companion object {
        private const val SOURCE_NAME = "tencent"
        private const val DAILY_LIMIT = 120
        private const val MAX_DAILY_LIMIT = 5_000
        private val SUPPORTED_CANDLE_BASES = setOf(
            CandleAdjustmentBasis.FORWARD_ADJUSTED,
            CandleAdjustmentBasis.RAW,
        )
    }
}
