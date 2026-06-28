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
) : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return (type == InstrumentType.FUND || type == InstrumentType.ETF) && region == Region.CN
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return false
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        val body = runCatching { fundClient.getDailyNav(id.code, DAILY_NAV_ROWS) }.getOrNull() ?: fail()
        val nav = fundParser.parseDailyNav(body) ?: fail()
        return CollectedQuote(
            quote = Quote(
                instrumentId = id.canonical,
                last = Money.of(nav.nav, CNY),
                changePercent = nav.changePercent,
                timestamp = nav.navDate.atStartOfDay().toInstant(ZoneOffset.UTC),
            ),
            name = id.code,
        )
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
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney-fund-daily-nav"
        private const val CNY = "CNY"
        private const val DAILY_NAV_ROWS = 1
    }
}
