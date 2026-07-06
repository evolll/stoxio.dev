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
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Collects open-ended fund data from EastMoney.
 *
 * Open-ended funds are priced by unit net value (NAV), not by exchange OHLCV. The general
 * EastMoney push2 quote path returns zero for a fund code, so funds get this dedicated collector that
 * reads the fund-specific endpoints instead: the JSONP estimate for the latest NAV quote and the
 * pingzhongdata history for the NAV chart.
 *
 * This collector advertises FUND only, and is the single collector that does so once the general
 * EastMoney collector dropped FUND, so [com.lamprism.stoxio.market.quote.PriceDataCollectorRegistry]
 * routes every FUND quote and candle here. NAV history is exposed as candles where every OHLC field
 * equals the NAV and volume is zero, so the existing chart renders a fund as a NAV line.
 *
 * @author RollW
 */
@Service
@Order(10)
class EastMoneyFundCollector(
    private val client: EastMoneyFundClient,
    objectMapper: ObjectMapper,
    private val healthMonitor: SourceHealthMonitor,
) : PriceDataCollector {

    private val parser = EastMoneyFundParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return id.type == InstrumentType.FUND && id.region == Region.CN && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return id.type == InstrumentType.FUND &&
                id.region == Region.CN &&
                adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val body = runCatching {
            client.getEstimate(id.code)
        }.getOrElse { cause ->
            fail(cause)
        }
        val quote = parser.parseQuote(id.code, body)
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
        // The NAV history endpoint returns the full daily NAV series regardless of period; only daily
        // NAV points exist for a fund, so non-daily periods reuse the same series rather than failing.
        val body = runCatching {
            client.getNavHistory(id.code)
        }.getOrElse { cause ->
            fail(cause)
        }
        val candles = parser.parseNavHistory(body)
        healthMonitor.recordSuccess(SOURCE_NAME)
        return candles.filter { candle ->
            !candle.date.isBefore(startDate) && !candle.date.isAfter(endDate)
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
        private const val SOURCE_NAME = "eastmoney-fund"
    }
}
