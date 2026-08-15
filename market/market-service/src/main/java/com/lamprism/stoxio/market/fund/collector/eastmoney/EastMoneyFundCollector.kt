package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.network.health.SourceFailureDetails
import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceRequestPermit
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
 * routes every FUND quote and candle here. The pingzhongdata history is the primary quote source;
 * NAV history is exposed as candles where every OHLC field equals the NAV and volume is zero, so the
 * existing chart renders a fund as a NAV line.
 *
 * @author RollW
 */
@Service
@Order(10)
class EastMoneyFundCollector(
    private val client: EastMoneyFundClient,
    objectMapper: ObjectMapper,
    private val healthMonitor: MarketSourceHealth,
) : PriceDataCollector {

    private val parser = EastMoneyFundParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return id.type == InstrumentType.FUND && id.region == Region.CN && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return id.type == InstrumentType.FUND &&
                id.region == Region.CN &&
                adjustmentBasis in SUPPORTED_CANDLE_BASES &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()

        // The desktop fund page now sources its data from pingzhongdata and no longer requests the
        // fundgz estimate endpoint, so pingzhongdata is the primary quote path here too. The
        // constituent-weighted intraday estimate is computed later by FundQueryImpl.
        val historyBody = runCatching { client.getNavHistory(id.code, permit.requestContext) }.getOrElse { cause ->
            fail(permit, cause)
        }
        val quote = runCatching {
            parser.parseLatestQuote(id.code, historyBody)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        if (quote.last.amount.signum() == 0) {
            fail(permit)
        }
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
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        // The NAV history endpoint returns the full daily NAV series regardless of period; only daily
        // NAV points exist for a fund, so non-daily periods reuse the same series rather than failing.
        val body = runCatching {
            client.getNavHistory(id.code, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        val candles = runCatching {
            parser.parseNavHistory(body, startDate, endDate)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        healthMonitor.recordSuccess(permit)
        return candles
    }

    private fun fail(permit: SourceRequestPermit): Nothing {
        healthMonitor.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
        return unavailable()
    }

    private fun fail(permit: SourceRequestPermit, cause: Throwable): Nothing {
        val details = SourceFailureDetails.from(cause)
        healthMonitor.recordFailure(permit, details.kind, details.retryAfter)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
    }

    private fun unavailable(): Nothing {
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney-fund"
        private val SUPPORTED_CANDLE_BASES = setOf(
            CandleAdjustmentBasis.FORWARD_ADJUSTED,
            CandleAdjustmentBasis.UNIT_NAV,
        )
    }
}
