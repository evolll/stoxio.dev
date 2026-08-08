package com.lamprism.stoxio.market.fund.collector.ths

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
import com.lamprism.stoxio.network.health.SourceRequestPermit
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Low-priority fund NAV quote fallback backed by Tonghuashun.
 *
 * @author RollW
 */
@Service
@Order(50)
class ThsFundCollector(
    private val client: ThsFundClient,
    objectMapper: ObjectMapper,
    private val healthMonitor: MarketSourceHealth,
) : PriceDataCollector {

    private val parser = ThsFundParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return id.type == InstrumentType.FUND && id.region == Region.CN && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return false
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getFund(id.code, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        val quote = runCatching {
            parser.parseQuote(id.code, body)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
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
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    private fun fail(permit: SourceRequestPermit): Nothing {
        healthMonitor.recordFailure(permit)
        return unavailable()
    }

    private fun fail(permit: SourceRequestPermit, cause: Throwable): Nothing {
        healthMonitor.recordFailure(permit)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
    }

    private fun unavailable(): Nothing {
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val SOURCE_NAME = "ths-fund"
    }
}
