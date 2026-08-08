package com.lamprism.stoxio.market.quote.collector.stooq

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.network.health.SourceRequestPermit
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Last-resort daily-candle source for US stocks and ETFs, backed by Stooq's keyless CSV history.
 *
 * Ordered last so it runs only when both the native overseas source (Yahoo) and the domestic sources
 * have failed to produce US-stock history. Stooq has no realtime feed, so it serves candles only and
 * never claims quote support. Daily bars are the only period Stooq exposes through this CSV endpoint.
 *
 * @author RollW
 */
@Service
@Order(60)
class StooqPriceCollector(
    private val client: StooqClient,
    private val healthMonitor: MarketSourceHealth,
    private val configProvider: ConfigProvider,
) : PriceDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return false
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return (id.type == InstrumentType.STOCK || id.type == InstrumentType.ETF) &&
                id.region == Region.US &&
                adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED &&
                isEnabled() &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(
        id: InstrumentId,
        period: CandlePeriod,
        adjustmentBasis: CandleAdjustmentBasis,
    ): Boolean {
        return period == CandlePeriod.DAILY && supportsCandles(id, adjustmentBasis)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        if (period != CandlePeriod.DAILY) {
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        }
        val symbol = StooqSymbolFormat.format(id.code, id.type, id.region)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val csv = runCatching {
            client.getDailyCsv(symbol, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        if (csv == null) {
            fail(permit)
        }
        val candles = runCatching {
            parseCsv(csv, CURRENCY)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        healthMonitor.recordSuccess(permit)
        return candles.filter { candle ->
            !candle.date.isBefore(startDate) && !candle.date.isAfter(endDate)
        }
    }

    /**
     * Parses the Stooq CSV (`Date,Open,High,Low,Close,Volume`) into bars, oldest first. The header
     * row is skipped and any row that is short or carries an unparseable date or close is dropped, so
     * one malformed line never fails the whole series.
     */
    private fun parseCsv(csv: String, currency: String): List<Candle> {
        return csv.lineSequence()
            .drop(1)
            .mapNotNull { line -> parseLine(line, currency) }
            .toList()
    }

    private fun parseLine(line: String, currency: String): Candle? {
        if (line.isBlank()) {
            return null
        }
        val parts = line.split(",")
        if (parts.size < CSV_MIN_FIELDS) {
            return null
        }
        val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return null
        val close = parts[4].toDoubleOrNull() ?: return null
        return Candle(
            date = date,
            open = Money.of(parts[1].toDoubleOrNull() ?: close, currency),
            high = Money.of(parts[2].toDoubleOrNull() ?: close, currency),
            low = Money.of(parts[3].toDoubleOrNull() ?: close, currency),
            close = Money.of(close, currency),
            volume = parts[5].toLongOrNull() ?: 0L,
        )
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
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
        private const val SOURCE_NAME = "stooq"

        // Stooq serves only US stocks here, which trade in USD.
        private const val CURRENCY = "USD"
        private const val CSV_MIN_FIELDS = 6
    }
}
