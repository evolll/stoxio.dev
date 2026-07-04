package com.lamprism.stoxio.market.quote.collector.tencent

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.config.SourceHealthMonitor
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import java.time.LocalDate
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
    private val healthMonitor: SourceHealthMonitor,
) : PriceDataCollector {

    private val quoteParser = TencentQuoteParser()
    private val klineParser = TencentResponseParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return supports(id.type, id.region) && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return supports(id.type, id.region) &&
                adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val tencentSymbol = TencentSymbolFormat.format(id.code, id.type, id.region)
        val body = runCatching {
            quoteClient.getQuote(tencentSymbol)
        }.getOrElse { cause ->
            fail(cause)
        }
        val quote = quoteParser.parseQuote(id.code, body, InstrumentCurrency.of(id.type, id.region)) ?: fail()
        healthMonitor.recordSuccess(SOURCE_NAME)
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
        val body = runCatching {
            klineClient.getDailyKline(tencentSymbol, DAILY_LIMIT)
        }.getOrElse { cause ->
            fail(cause)
        }
        val candles = klineParser.parseDailyKline(body, tencentSymbol, InstrumentCurrency.of(id.type, id.region))
        healthMonitor.recordSuccess(SOURCE_NAME)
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

    private fun fail(): Nothing {
        healthMonitor.recordFailure(SOURCE_NAME)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    private fun fail(cause: Throwable): Nothing {
        healthMonitor.recordFailure(SOURCE_NAME)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
    }

    companion object {
        private const val SOURCE_NAME = "tencent"
        private const val DAILY_LIMIT = 120
    }
}
