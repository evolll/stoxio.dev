package com.lamprism.stoxio.market.collector.fund

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Quote
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Latest published fund NAV collector backed by EastMoney F10.
 *
 * @author RollW
 */
@Service
@Order(40)
class EastMoneyFundDailyNavCollector(
    private val fundClient: EastMoneyFundClient,
    private val fundParser: EastMoneyFundParser,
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
        val body = runCatching { fundClient.getDailyNav(id.code, DAILY_NAV_ROWS) }.getOrElse { cause ->
            fail(cause)
        } ?: fail()
        val nav = fundParser.parseDailyNav(body) ?: fail()
        val quote = CollectedQuote(
            quote = Quote(
                instrumentId = id.canonical,
                last = Money.of(nav.nav, CNY),
                changePercent = nav.changePercent,
                timestamp = nav.navDate.atStartOfDay().toInstant(ZoneOffset.UTC),
            ),
            name = id.code,
        )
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
