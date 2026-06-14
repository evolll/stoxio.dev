package com.lamprism.stoxio.market.collector.tencent

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Quote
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
@Order(30)
class TencentMarketCollector(
    private val quoteClient: TencentQuoteClient,
    private val quoteParser: TencentQuoteParser,
    private val klineClient: TencentKlineClient,
    private val klineParser: TencentResponseParser,
) : MarketDataCollector {

    override val sourceName: String get() = "tencent"

    override fun supportsQuote(type: InstrumentType): Boolean {
        return type in SUPPORTED_TYPES
    }

    override fun supportsCandles(type: InstrumentType): Boolean {
        return type in SUPPORTED_TYPES
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val tencentSymbol = TencentSymbolFormat.format(id.code, id.type)
        val body = runCatching {
            quoteClient.getQuote(tencentSymbol)
        }.getOrElse { cause ->
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
        }
        return quoteParser.parseQuote(id.code, body, currencyOf(id.type))
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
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
        val tencentSymbol = TencentSymbolFormat.format(id.code, id.type)
        val body = runCatching {
            klineClient.getDailyKline(tencentSymbol, DAILY_LIMIT)
        }.getOrElse { cause ->
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
        }
        val candles = klineParser.parseDailyKline(body, tencentSymbol, currencyOf(id.type))
        if (startDate == null && endDate == null) {
            return candles
        }
        return candles.filter { candle ->
            (startDate == null || !candle.date.isBefore(startDate)) &&
                (endDate == null || !candle.date.isAfter(endDate))
        }
    }

    private fun currencyOf(type: InstrumentType): String = when (type) {
        InstrumentType.STOCK_HK -> "HKD"
        InstrumentType.STOCK_US -> "USD"
        else -> "CNY"
    }

    companion object {
        private const val DAILY_LIMIT = 120

        private val SUPPORTED_TYPES = setOf(
            InstrumentType.STOCK_CN,
            InstrumentType.STOCK_US,
            InstrumentType.STOCK_HK,
            InstrumentType.INDEX,
        )
    }
}
