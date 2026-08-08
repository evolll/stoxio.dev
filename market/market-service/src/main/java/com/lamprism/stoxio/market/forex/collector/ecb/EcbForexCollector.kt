package com.lamprism.stoxio.market.forex.collector.ecb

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
import com.lamprism.stoxio.market.forex.collector.ForexPair
import com.lamprism.stoxio.market.forex.collector.ForexPairParser
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.network.health.SourceRequestPermit
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * ECB reference-rate fallback for EUR currency pairs.
 *
 * @author RollW
 */
@Service
@Order(50)
class EcbForexCollector(
    private val client: EcbForexClient,
    private val healthMonitor: MarketSourceHealth,
    private val configProvider: ConfigProvider,
    private val clock: Clock,
) : PriceDataCollector {

    private val pairParser = ForexPairParser()

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return id.type == InstrumentType.CURRENCY &&
                id.region == Region.GLOBAL &&
                isEnabled() &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return id.type == InstrumentType.CURRENCY &&
                id.region == Region.GLOBAL &&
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
        val pair = pairParser.parse(id.code) ?: unavailable()
        val key = keyOf(pair) ?: unavailable()
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getCsv(FLOW_EXR, key, QUOTE_OBSERVATIONS, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        val rate = runCatching {
            parseRows(body, pair).lastOrNull()
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        healthMonitor.recordSuccess(permit)
        return Quote(
            instrumentId = id.canonical,
            last = Money.of(rate.value, pair.quote),
            changePercent = 0.0,
            timestamp = rate.date.atStartOfDay().toInstant(ZoneOffset.UTC),
        )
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
        val pair = pairParser.parse(id.code) ?: unavailable()
        val key = keyOf(pair) ?: unavailable()
        val observations = historyObservations(startDate)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getCsv(FLOW_EXR, key, observations, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        val candles = runCatching {
            parseRows(body, pair)
                .filter { row -> !row.date.isBefore(startDate) && !row.date.isAfter(endDate) }
                .map { row ->
                    val money = Money.of(row.value, pair.quote)
                    Candle(row.date, money, money, money, money, 0L)
                }
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        healthMonitor.recordSuccess(permit)
        return candles
    }

    private fun keyOf(pair: ForexPair): String? {
        if (pair.base == EUR && pair.quote != EUR) {
            return "D.${pair.quote}.EUR.SP00.A"
        }
        if (pair.quote == EUR && pair.base != EUR) {
            return "D.${pair.base}.EUR.SP00.A"
        }
        return null
    }

    private fun parseRows(body: String, pair: ForexPair): List<EcbRateRow> {
        val lines = body.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.size < MIN_CSV_LINES) {
            return emptyList()
        }
        val headers = splitCsvLine(lines.first())
        val dateIndex = headers.indexOf(TIME_PERIOD)
        val valueIndex = headers.indexOf(OBS_VALUE)
        if (dateIndex < 0 || valueIndex < 0) {
            return emptyList()
        }
        return lines.drop(1).mapNotNull { line -> parseRow(line, dateIndex, valueIndex, pair) }.sortedBy { it.date }
    }

    private fun parseRow(line: String, dateIndex: Int, valueIndex: Int, pair: ForexPair): EcbRateRow? {
        val cells = splitCsvLine(line)
        if (cells.size <= dateIndex || cells.size <= valueIndex) {
            return null
        }
        val date = runCatching { LocalDate.parse(cells[dateIndex]) }.getOrNull() ?: return null
        val eurBaseValue = cells[valueIndex].toBigDecimalOrNull() ?: return null
        val value = if (pair.base == EUR) {
            eurBaseValue
        } else {
            BigDecimal.ONE.divide(eurBaseValue, RATE_SCALE, RoundingMode.HALF_UP)
        }
        return EcbRateRow(date, value)
    }

    private fun splitCsvLine(line: String): List<String> {
        val cells = ArrayList<String>()
        val current = StringBuilder()
        var inQuote = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '"') {
                if (inQuote && i + 1 < line.length && line[i + 1] == '"') {
                    current.append('"')
                    i++
                } else {
                    inQuote = !inQuote
                }
            } else if (ch == ',' && !inQuote) {
                cells.add(current.toString())
                current.setLength(0)
            } else {
                current.append(ch)
            }
            i++
        }
        cells.add(current.toString())
        return cells
    }

    private fun historyObservations(startDate: LocalDate): Int {
        val days =
            java.time.temporal.ChronoUnit.DAYS.between(startDate, LocalDate.now(clock.withZone(ZoneOffset.UTC))).toInt()
        return days.coerceIn(MIN_HISTORY_OBSERVATIONS, MAX_HISTORY_OBSERVATIONS)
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

    private data class EcbRateRow(
        val date: LocalDate,
        val value: BigDecimal,
    )

    companion object {
        private const val SOURCE_NAME = "ecb"
        private const val FLOW_EXR = "EXR"
        private const val EUR = "EUR"
        private const val TIME_PERIOD = "TIME_PERIOD"
        private const val OBS_VALUE = "OBS_VALUE"
        private const val QUOTE_OBSERVATIONS = 5
        private const val MIN_HISTORY_OBSERVATIONS = 10
        private const val MAX_HISTORY_OBSERVATIONS = 2600
        private const val MIN_CSV_LINES = 2
        private const val RATE_SCALE = 10
    }
}
