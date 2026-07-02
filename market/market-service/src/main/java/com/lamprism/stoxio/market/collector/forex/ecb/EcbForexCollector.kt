package com.lamprism.stoxio.market.collector.forex.ecb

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
import com.lamprism.stoxio.market.Quote
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.collector.MarketSourceConfigKeys
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import com.lamprism.stoxio.market.collector.forex.ForexPair
import com.lamprism.stoxio.market.collector.forex.ForexPairParser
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
    private val pairParser: ForexPairParser,
    private val healthMonitor: SourceHealthMonitor,
    private val configProvider: ConfigProvider,
    private val clock: Clock,
) : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return type == InstrumentType.CURRENCY &&
                region == Region.GLOBAL &&
                isEnabled() &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return type == InstrumentType.CURRENCY &&
                region == Region.GLOBAL &&
                isEnabled() &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        val pair = pairParser.parse(id.code) ?: fail()
        val body = client.getCsv(FLOW_EXR, keyOf(pair) ?: fail(), QUOTE_OBSERVATIONS) ?: fail()
        val rate = parseRows(body, pair).lastOrNull() ?: fail()
        healthMonitor.recordSuccess(SOURCE_NAME)
        return CollectedQuote(
            quote = Quote(
                instrumentId = id.canonical,
                last = Money.of(rate.value, pair.quote),
                changePercent = 0.0,
                timestamp = rate.date.atStartOfDay().toInstant(ZoneOffset.UTC),
            ),
            name = "${pair.base}/${pair.quote}",
        )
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
        val pair = pairParser.parse(id.code) ?: fail()
        val body = client.getCsv(FLOW_EXR, keyOf(pair) ?: fail(), historyObservations(startDate)) ?: fail()
        val candles = parseRows(body, pair)
            .filter { row -> (startDate == null || !row.date.isBefore(startDate)) && (endDate == null || !row.date.isAfter(endDate)) }
            .map { row ->
                val money = Money.of(row.value, pair.quote)
                Candle(row.date, money, money, money, money, 0L)
            }
        healthMonitor.recordSuccess(SOURCE_NAME)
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

    private fun historyObservations(startDate: LocalDate?): Int {
        if (startDate == null) {
            return DEFAULT_HISTORY_OBSERVATIONS
        }
        val days = java.time.temporal.ChronoUnit.DAYS.between(startDate, LocalDate.now(clock.withZone(ZoneOffset.UTC))).toInt()
        return days.coerceIn(MIN_HISTORY_OBSERVATIONS, MAX_HISTORY_OBSERVATIONS)
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    private fun fail(): Nothing {
        healthMonitor.recordFailure(SOURCE_NAME)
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
        private const val DEFAULT_HISTORY_OBSERVATIONS = 520
        private const val MIN_HISTORY_OBSERVATIONS = 10
        private const val MAX_HISTORY_OBSERVATIONS = 2600
        private const val MIN_CSV_LINES = 2
        private const val RATE_SCALE = 10
    }
}
