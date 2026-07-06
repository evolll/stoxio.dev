package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.common.Money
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
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Latest published fund NAV collector backed by EastMoney F10.
 *
 * @author RollW
 */
@Service
@Order(40)
class EastMoneyFundDailyNavCollector(
    private val fundClient: EastMoneyFundClient,
    objectMapper: ObjectMapper,
    private val healthMonitor: SourceHealthMonitor,
) : PriceDataCollector {

    private val fundParser = EastMoneyFundParser(objectMapper)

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
        val body = runCatching { fundClient.getDailyNav(id.code, DAILY_NAV_ROWS) }.getOrElse { cause ->
            fail(cause)
        }
        val nav = fundParser.parseDailyNav(body) ?: fail()
        val quote = Quote(
            instrumentId = id.canonical,
            last = Money.of(nav.nav, CNY),
            changePercent = nav.changePercent,
            timestamp = nav.navDate.atStartOfDay().toInstant(ZoneOffset.UTC),
        )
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

    private fun fail(cause: Throwable): Nothing {
        healthMonitor.recordFailure(SOURCE_NAME)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney-fund-daily-nav"
        private const val CNY = "CNY"
        private const val DAILY_NAV_ROWS = 1
    }
}
