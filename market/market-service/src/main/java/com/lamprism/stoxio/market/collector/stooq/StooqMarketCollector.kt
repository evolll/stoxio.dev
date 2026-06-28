package com.lamprism.stoxio.market.collector.stooq

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.collector.MarketSourceConfigKeys
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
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
class StooqMarketCollector(
    private val client: StooqClient,
    private val healthMonitor: SourceHealthMonitor,
    private val configProvider: ConfigProvider,
) : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return false
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return (type == InstrumentType.STOCK || type == InstrumentType.ETF) &&
                region == Region.US &&
                isEnabled() &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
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
        val symbol = StooqSymbolFormat.format(id.code, id.type, id.region)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val csv = client.getDailyCsv(symbol)
        if (csv == null) {
            healthMonitor.recordFailure(SOURCE_NAME)
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        }
        healthMonitor.recordSuccess(SOURCE_NAME)
        val candles = parseCsv(csv, CURRENCY)
        if (startDate == null && endDate == null) {
            return candles
        }
        return candles.filter { candle ->
            (startDate == null || !candle.date.isBefore(startDate)) &&
                    (endDate == null || !candle.date.isAfter(endDate))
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

    companion object {
        private const val SOURCE_NAME = "stooq"

        // Stooq serves only US stocks here, which trade in USD.
        private const val CURRENCY = "USD"
        private const val CSV_MIN_FIELDS = 6
    }
}
