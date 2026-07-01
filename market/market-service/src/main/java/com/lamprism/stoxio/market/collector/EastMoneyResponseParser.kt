package com.lamprism.stoxio.market.collector

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.Quote
import com.lamprism.stoxio.market.calendar.MarketRegion
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Translates EastMoney push2 JSON into domain models.
 *
 * Field mapping carried over from the AKShare _em endpoints:
 *
 * - data.f43 latest price
 * - data.f57 symbol code
 * - data.f58 name
 * - data.f170 day change percent
 *
 * For candle bars (push2his) each entry is a comma joined string:
 * "date,open,close,high,low,volume,...". Open/high/low/close are plain decimals there, so no
 * scaling is applied to candles. The forex push2his payload shares this column order, so the same
 * parser serves equities and foreign exchange.
 *
 * Parsing is defensive: a missing or malformed field yields a sensible default rather than an
 * exception, because one bad upstream payload should not crash collection.
 *
 * @author RollW
 */
@Component
class EastMoneyResponseParser(
    private val objectMapper: ObjectMapper,
) {

    /**
     * Parses a push2 quote payload into a [CollectedQuote] for [symbol], carrying the snapshot and the
     * parsed name separately.
     *
     * With fltt=2, EastMoney returns price and change percent as plain floats (no scaling).
     */
    fun parseQuote(symbol: String, body: String, currency: String = DEFAULT_CURRENCY): CollectedQuote {
        val data = readData(body)
        val last = data?.path("f43")?.asDouble(0.0) ?: 0.0
        val changePercent = data?.path("f170")?.asDouble(0.0) ?: 0.0
        val name = data?.path("f58")?.asString(symbol).orEmpty().ifEmpty { symbol }
        return CollectedQuote(
            quote = Quote(
                instrumentId = symbol,
                last = Money.of(last, currency),
                changePercent = changePercent,
                timestamp = Instant.now(),
            ),
            name = name,
        )
    }

    /**
     * Parses a push2 `ulist.np` batch payload (`data.diff[]`) into quote results keyed by secid
     * ("market.code", i.e. "f13.f12") — the same form the request was built from, so callers can map
     * each row back to its instrument. Rows must carry `f12` (code) and `f13` (market); [currencyOf]
     * supplies the currency per secid, since one batch can mix markets (HK/US/CN). A row with a zero or
     * missing price is skipped so callers never cache a non-quote.
     */
    fun parseBatchQuotes(body: String, currencyOf: (secid: String) -> String): Map<String, CollectedQuote> {
        val diff = readData(body)?.path("diff") ?: return emptyMap()
        if (!diff.isArray) {
            return emptyMap()
        }
        val result = LinkedHashMap<String, CollectedQuote>()
        for (node in diff) {
            val code = node.path("f12").asString("")
            val market = node.path("f13").asInt(-1)
            if (code.isEmpty() || market < 0) {
                continue
            }
            val last = node.path("f43").asDouble(0.0)
            if (last == 0.0) {
                continue
            }
            val secid = "$market.$code"
            val name = node.path("f58").asString(code).ifEmpty { code }
            result[secid] = CollectedQuote(
                quote = Quote(
                    instrumentId = code,
                    last = Money.of(last, currencyOf(secid)),
                    changePercent = node.path("f170").asDouble(0.0),
                    timestamp = Instant.now(),
                ),
                name = name,
            )
        }
        return result
    }

    /**
     * Parses a push2his candle payload into bars, oldest first.
     */
    fun parseCandles(
        body: String,
        currency: String = DEFAULT_CURRENCY,
        period: CandlePeriod = CandlePeriod.DAILY,
        zoneId: ZoneId = MarketRegion.CN.zoneId,
    ): List<Candle> {
        val klines = readData(body)?.path("klines") ?: return emptyList()
        if (!klines.isArray) {
            return emptyList()
        }
        return klines.mapNotNull { node -> parseCandleLine(node.asString(""), currency, period, zoneId) }
    }

    private fun parseCandleLine(
        line: String,
        currency: String,
        period: CandlePeriod,
        zoneId: ZoneId,
    ): Candle? {
        val parts = line.split(",")
        // A valid candle carries at least date, open, close, high, low, volume.
        if (parts.size < CANDLE_MIN_FIELDS) {
            return null
        }
        val barAt = parseBarAt(parts[0], period, zoneId) ?: return null
        return Candle(
            barAt = barAt,
            open = Money.of(parts[1].toDoubleOrNull() ?: 0.0, currency),
            close = Money.of(parts[2].toDoubleOrNull() ?: 0.0, currency),
            high = Money.of(parts[3].toDoubleOrNull() ?: 0.0, currency),
            low = Money.of(parts[4].toDoubleOrNull() ?: 0.0, currency),
            volume = parts[5].toLongOrNull() ?: 0L,
            period = period,
        )
    }

    private fun parseBarAt(value: String, period: CandlePeriod, zoneId: ZoneId): OffsetDateTime? {
        if (period == CandlePeriod.DAILY || period == CandlePeriod.WEEKLY || period == CandlePeriod.MONTHLY) {
            return runCatching { LocalDate.parse(value).atStartOfDay().atOffset(ZoneOffset.UTC) }.getOrNull()
        }
        val dateTime = parseDateTime(value) ?: return null
        return dateTime.atZone(zoneId).toOffsetDateTime()
    }

    private fun parseDateTime(value: String): LocalDateTime? {
        // EastMoney minute bars are usually "yyyy-MM-dd HH:mm:ss"; keep ISO parsing as a fallback
        // for sources that already return "yyyy-MM-ddTHH:mm:ss".
        return runCatching { LocalDateTime.parse(value, DATE_TIME_FORMAT) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(value) }.getOrNull()
    }

    private fun readData(body: String): JsonNode? =
        // A malformed body is treated as empty so callers fall back to defaults instead of failing.
        runCatching { objectMapper.readTree(body) }.getOrNull()?.path("data")?.takeUnless { it.isMissingNode }

    companion object {
        private val DATE_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        private const val CANDLE_MIN_FIELDS = 6
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
