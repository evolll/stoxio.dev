package com.lamprism.stoxio.market.collector.tencent

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.InstrumentCurrency
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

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
class TencentMarketCollector(
    private val quoteClient: TencentQuoteClient,
    private val quoteParser: TencentQuoteParser,
    private val klineClient: TencentKlineClient,
    private val klineParser: TencentResponseParser,
    private val healthMonitor: SourceHealthMonitor,
) : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return supports(type, region) && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return supports(type, region) && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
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
        startDate: LocalDate?,
        endDate: LocalDate?,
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
        if (startDate == null && endDate == null) {
            return candles
        }
        return candles.filter { candle ->
            (startDate == null || !candle.date.isBefore(startDate)) &&
                    (endDate == null || !candle.date.isAfter(endDate))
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
