package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.config.SourceHealthMonitor
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyResponseParser
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Listed fund market-price collector backed by EastMoney push2.
 *
 * @author RollW
 */
@Service
@Order(30)
class FundExchangeQuoteCollector(
    private val exchangeQuoteClient: FundExchangeQuoteClient,
    objectMapper: ObjectMapper,
    private val healthMonitor: SourceHealthMonitor,
) : PriceDataCollector {

    private val quoteParser = EastMoneyResponseParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return (id.type == InstrumentType.FUND || id.type == InstrumentType.ETF) &&
                id.region == Region.CN &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return false
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val body = exchangeQuoteClient.getQuote(id.code) ?: fail()
        val quote = quoteParser.parseQuote(id.canonical, body, CNY)
        if (quote.last.amount.signum() == 0) {
            fail()
        }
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
