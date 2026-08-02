package com.lamprism.stoxio.market.upstream.eastmoney

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.quote.Quote
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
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
class EastMoneyResponseParser(
    private val objectMapper: ObjectMapper,
) {

    /**
     * Parses a push2 quote payload into a [Quote] for [symbol].
     *
     * With fltt=2, EastMoney returns price and change percent as plain floats (no scaling).
     */
    fun parseQuote(symbol: String, body: ByteArray, currency: String = DEFAULT_CURRENCY): Quote {
        return parseQuote(symbol, readData(body), currency)
    }

    fun parseQuote(symbol: String, body: String, currency: String = DEFAULT_CURRENCY): Quote {
        return parseQuote(symbol, readData(body), currency)
    }

    private fun parseQuote(symbol: String, data: JsonNode?, currency: String): Quote {
        val last = data?.path("f43")?.asDouble(0.0) ?: 0.0
        val changePercent = data?.path("f170")?.asDouble(0.0) ?: 0.0
        return Quote(
            instrumentId = symbol,
            last = Money.of(last, currency),
            changePercent = changePercent,
            timestamp = Instant.now(),
            open = moneyOrNull(data, "f46", currency),
            high = moneyOrNull(data, "f44", currency),
            low = moneyOrNull(data, "f45", currency),
            volume = positiveLongOrNull(data?.path("f47")),
        )
    }

    /**
     * Parses a push2 `ulist.np` batch payload (`data.diff[]`) into quote results keyed by secid
     * ("market.code", i.e. "f13.f12") — the same form the request was built from, so callers can map
     * each row back to its instrument. Rows must carry `f12` (code) and `f13` (market); [currencyOf]
     * supplies the currency per secid, since one batch can mix markets (HK/US/CN). A row with a zero or
     * missing price is skipped so callers never cache a non-quote.
     */
    fun parseBatchQuotes(body: ByteArray, currencyOf: (secid: String) -> String): Map<String, Quote> {
        return parseBatchQuotes(readData(body), currencyOf)
    }

    fun parseBatchQuotes(body: String, currencyOf: (secid: String) -> String): Map<String, Quote> {
        return parseBatchQuotes(readData(body), currencyOf)
    }

    private fun parseBatchQuotes(data: JsonNode?, currencyOf: (secid: String) -> String): Map<String, Quote> {
        val diff = data?.path("diff") ?: return emptyMap()
        if (!diff.isArray) {
            return emptyMap()
        }
        val result = LinkedHashMap<String, Quote>()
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
            result[secid] = Quote(
                instrumentId = code,
                last = Money.of(last, currencyOf(secid)),
                changePercent = node.path("f170").asDouble(0.0),
                timestamp = Instant.now(),
                open = moneyOrNull(node, "f46", currencyOf(secid)),
                high = moneyOrNull(node, "f44", currencyOf(secid)),
                low = moneyOrNull(node, "f45", currencyOf(secid)),
                volume = positiveLongOrNull(node.path("f47")),
            )
        }
        return result
    }

    /**
     * Parses a push2his candle payload into bars, oldest first.
     */
    fun parseCandles(
        body: ByteArray,
        currency: String = DEFAULT_CURRENCY,
        period: CandlePeriod = CandlePeriod.DAILY,
        zoneId: ZoneId = MarketRegion.CN.zoneId,
    ): List<Candle> {
        return parseCandleLines(readData(body), "klines", currency, period, zoneId)
    }

    fun parseCandles(
        body: String,
        currency: String = DEFAULT_CURRENCY,
        period: CandlePeriod = CandlePeriod.DAILY,
        zoneId: ZoneId = MarketRegion.CN.zoneId,
    ): List<Candle> {
        return parseCandleLines(readData(body), "klines", currency, period, zoneId)
    }

    /**
     * Parses the recent one-minute trend payload returned by EastMoney's `trends2` endpoint.
     */
    fun parseIntradayCandles(
        body: ByteArray,
        currency: String = DEFAULT_CURRENCY,
        period: CandlePeriod = CandlePeriod.MIN_1,
        zoneId: ZoneId = MarketRegion.CN.zoneId,
    ): List<Candle> {
        return parseCandleLines(readData(body), "trends", currency, period, zoneId)
    }

    fun parseIntradayCandles(
        body: String,
        currency: String = DEFAULT_CURRENCY,
        period: CandlePeriod = CandlePeriod.MIN_1,
        zoneId: ZoneId = MarketRegion.CN.zoneId,
    ): List<Candle> {
        return parseCandleLines(readData(body), "trends", currency, period, zoneId)
    }

    private fun parseCandleLines(
        data: JsonNode?,
        fieldName: String,
        currency: String,
        period: CandlePeriod,
        zoneId: ZoneId,
    ): List<Candle> {
        val lines = data?.path(fieldName) ?: return emptyList()
        if (!lines.isArray) {
            return emptyList()
        }
        return lines.mapNotNull { node -> parseCandleLine(node.asString(""), currency, period, zoneId) }
    }

    private fun moneyOrNull(node: JsonNode?, fieldName: String, currency: String): Money? {
        val value = node?.path(fieldName)?.asDouble(0.0) ?: return null
        return value.takeIf { amount -> amount != 0.0 }?.let { amount -> Money.of(amount, currency) }
    }

    private fun positiveLongOrNull(node: JsonNode?): Long? {
        val value = node?.asLong(0L) ?: return null
        return value.takeIf { amount -> amount > 0L }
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
        // EastMoney minute bars may omit seconds in the trends2 payload; keep ISO parsing as a
        // fallback for sources that already return "yyyy-MM-ddTHH:mm:ss".
        return DATE_TIME_FORMATS.asSequence()
            .mapNotNull { formatter -> runCatching { LocalDateTime.parse(value, formatter) }.getOrNull() }
            .firstOrNull()
            ?: runCatching { LocalDateTime.parse(value) }.getOrNull()
    }

    private fun readData(body: String): JsonNode? =
        // A malformed body is treated as empty so callers fall back to defaults instead of failing.
        runCatching { objectMapper.readTree(body) }.getOrNull()?.path("data")?.takeUnless { it.isMissingNode }

    private fun readData(body: ByteArray): JsonNode? =
        // A malformed body is treated as empty so callers fall back to defaults instead of failing.
        runCatching { objectMapper.readTree(body) }.getOrNull()?.path("data")?.takeUnless { it.isMissingNode }

    companion object {
        private val DATE_TIME_FORMATS = listOf(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        )
        private const val CANDLE_MIN_FIELDS = 6
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
