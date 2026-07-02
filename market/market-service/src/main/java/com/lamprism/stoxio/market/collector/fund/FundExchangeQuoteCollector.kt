package com.lamprism.stoxio.market.collector.fund

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.collector.EastMoneyResponseParser
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Listed fund market-price collector backed by EastMoney push2.
 *
 * @author RollW
 */
@Service
@Order(30)
class FundExchangeQuoteCollector(
    private val exchangeQuoteClient: FundExchangeQuoteClient,
    private val quoteParser: EastMoneyResponseParser,
    private val healthMonitor: SourceHealthMonitor,
) : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return (type == InstrumentType.FUND || type == InstrumentType.ETF) &&
                region == Region.CN &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return false
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        val body = exchangeQuoteClient.getQuote(id.code) ?: fail()
        val quote = quoteParser.parseQuote(id.canonical, body, CNY)
        if (quote.quote.last.amount.signum() == 0) {
            fail()
        }
        healthMonitor.recordSuccess(SOURCE_NAME)
        return quote
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate?,
        endDate: LocalDate?,
    ): List<Candle> {
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    private fun fail(): Nothing {
        healthMonitor.recordFailure(SOURCE_NAME)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val SOURCE_NAME = "fund-exchange-quote"
        private const val CNY = "CNY"
    }
}
