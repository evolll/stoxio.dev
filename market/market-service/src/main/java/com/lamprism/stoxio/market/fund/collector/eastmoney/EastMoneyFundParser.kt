package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.fund.nav.FundNavSnapshot
import com.lamprism.stoxio.market.quote.Quote
import java.io.ByteArrayInputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.jsoup.Jsoup
import tools.jackson.core.JsonParser
import tools.jackson.core.JsonToken
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses the EastMoney fund payloads into domain models.
 *
 * The estimate body is a JSONP call "jsonpgz({...});" whose argument is a flat JSON object:
 *
 * - dwjz   the latest published unit net value (NAV)
 * - jzrq   the NAV date (yyyy-MM-dd)
 * - name   the fund name
 * - gsz    the intraday NAV estimate (may be absent outside trading hours)
 * - gszzl  the estimated change percent versus the last NAV
 *
 * The NAV history body is a JavaScript file; its Data_netWorthTrend assignment holds a JSON array of
 * "{x: epochMillis, y: nav, ...}" points. A fund has no OHLCV, so each history point becomes a candle
 * with open=high=low=close=nav and volume=0, which renders as a NAV line on the chart.
 *
 * Parsing is defensive: a malformed or partial body yields a zero quote or an empty history rather
 * than an exception, so one bad payload does not abort collection.
 *
 * @author RollW
 */
class EastMoneyFundParser(
    private val objectMapper: ObjectMapper,
) {

    /**
     * Parses the JSONP estimate body into a [Quote] for [code].
     *
     * The latest NAV (dwjz) is the quote's last price so a fund returns a non-zero value where the
     * equities quote path returned zero. A blank or malformed body yields a zero quote.
     */
    fun parseQuote(code: String, body: ByteArray): Quote {
        return parseQuote(code, readJsonpObject(body))
    }

    fun parseQuote(code: String, body: String): Quote {
        return parseQuote(code, readJsonpObject(body))
    }

    private fun parseQuote(code: String, node: JsonNode?): Quote {
        if (node == null) {
            return zeroQuote(code)
        }
        val last = node.path("dwjz").asString("").toDoubleOrNull() ?: 0.0
        val changePercent = node.path("gszzl").asString("").toDoubleOrNull() ?: 0.0
        return Quote(
            instrumentId = code,
            last = Money.of(last, CNY),
            changePercent = changePercent,
            timestamp = Instant.now(),
        )
    }

    /**
     * Parses the JSONP estimate body into official NAV figures for valuation, keeping the published
     * NAV, the intraday estimate and their date separate rather than collapsing them into one price.
     * Returns null when the body carries no usable published NAV.
     */
    fun parseNav(code: String, body: ByteArray): FundNavSnapshot? {
        return parseNav(code, readJsonpObject(body))
    }

    fun parseNav(code: String, body: String): FundNavSnapshot? {
        return parseNav(code, readJsonpObject(body))
    }

    private fun parseNav(code: String, node: JsonNode?): FundNavSnapshot? {
        if (node == null) {
            return null
        }
        val dwjz = node.path("dwjz").asString("").toDoubleOrNull() ?: return null
        val gsz = node.path("gsz").asString("").toDoubleOrNull()
        val gszzl = node.path("gszzl").asString("").toDoubleOrNull()
        val name = node.path("name").asString("").ifEmpty { code }
        val navDate = runCatching { LocalDate.parse(node.path("jzrq").asString("")) }.getOrNull()
        return FundNavSnapshot(
            name = name,
            nav = dwjz,
            estimatedNav = gsz,
            estimatedChangePercent = gszzl,
            navDate = navDate,
        )
    }

    /**
     * Parses the pingzhongdata body into NAV-history candles, oldest first.
     */
    fun parseNavHistory(body: ByteArray): List<Candle> {
        return parseNavHistoryStreaming(body)
    }

    fun parseNavHistory(body: String): List<Candle> {
        return parseNavHistory(body.toByteArray(Charsets.UTF_8))
    }

    /**
     * Parses only the requested NAV date range so callers do not materialize the full candle history.
     */
    fun parseNavHistory(body: ByteArray, startDate: LocalDate, endDate: LocalDate): List<Candle> {
        return parseNavHistoryStreaming(body, startDate, endDate)
    }

    fun parseNavHistory(body: String, startDate: LocalDate, endDate: LocalDate): List<Candle> {
        return parseNavHistory(body.toByteArray(Charsets.UTF_8), startDate, endDate)
    }

    fun parseLatestNav(code: String, body: ByteArray): FundNavSnapshot? {
        return parseLatestNav(code, latestNavPoints(body))
    }

    fun parseLatestNav(code: String, body: String): FundNavSnapshot? {
        return parseLatestNav(code, latestNavPoints(body.toByteArray(Charsets.UTF_8)))
    }

    private fun parseLatestNav(code: String, points: LatestNavPoints): FundNavSnapshot? {
        val latest = points.latest ?: return null
        val previous = points.previous
        val changePercent = if (previous != null && previous.nav != 0.0) {
            (latest.nav - previous.nav) / previous.nav * PERCENT_SCALE
        } else {
            0.0
        }
        return FundNavSnapshot(
            name = code,
            nav = latest.nav,
            estimatedNav = null,
            estimatedChangePercent = changePercent,
            navDate = latest.date,
        )
    }

    fun parseLatestQuote(code: String, body: ByteArray): Quote? {
        return parseLatestQuote(code, latestNavPoints(body))
    }

    fun parseLatestQuote(code: String, body: String): Quote? {
        return parseLatestQuote(code, latestNavPoints(body.toByteArray(Charsets.UTF_8)))
    }

    private fun parseLatestQuote(code: String, points: LatestNavPoints): Quote? {
        val nav = parseLatestNav(code, points) ?: return null
        val timestamp = nav.navDate?.atStartOfDay(SHANGHAI)?.toInstant() ?: Instant.now()
        return Quote(
            instrumentId = code,
            last = Money.of(nav.nav, CNY),
            changePercent = nav.estimatedChangePercent ?: 0.0,
            timestamp = timestamp,
        )
    }

    fun parseDailyNav(body: String): FundDailyNavSnapshot? {
        val content = extractContent(body) ?: return null
        val document = runCatching { Jsoup.parse(content) }.getOrNull() ?: return null
        val cells = document.select("tbody tr").firstOrNull()?.select("td") ?: return null
        if (cells.size < DAILY_NAV_MIN_COLUMNS) {
            return null
        }
        val navDate = runCatching { LocalDate.parse(cells[0].text().trim()) }.getOrNull() ?: return null
        val nav = cells[1].text().trim().toDoubleOrNull() ?: return null
        val changePercent = cells[3].text().trim().removeSuffix("%").toDoubleOrNull() ?: 0.0
        return FundDailyNavSnapshot(nav, changePercent, navDate)
    }

    private fun parseNavPoint(point: JsonNode): NavPoint? {
        val epochMillis = point.path("x").asLong(0L)
        if (epochMillis <= 0L) {
            return null
        }
        val nav = point.path("y").asDouble(0.0)
        if (nav == 0.0) {
            return null
        }
        val date = Instant.ofEpochMilli(epochMillis).atZone(SHANGHAI).toLocalDate()
        return NavPoint(date, nav)
    }

    private fun toCandle(point: NavPoint): Candle {
        // A fund has no intraday OHLC, so the NAV stands in for every price field.
        return Candle(
            date = point.date,
            open = Money.of(point.nav, CNY),
            high = Money.of(point.nav, CNY),
            low = Money.of(point.nav, CNY),
            close = Money.of(point.nav, CNY),
            volume = 0L,
        )
    }

    private fun latestNavPoints(body: ByteArray): LatestNavPoints {
        var previous: NavPoint? = null
        var latest: NavPoint? = null
        forEachNavPoint(body) { parsed ->
            previous = latest
            latest = parsed
        }
        return LatestNavPoints(previous, latest)
    }

    /**
     * Streams one point at a time so a long fund history never exists as one in-memory JSON tree.
     */
    private fun parseNavHistoryStreaming(
        body: ByteArray,
        startDate: LocalDate? = null,
        endDate: LocalDate? = null,
    ): List<Candle> {
        val candles = ArrayList<Candle>()
        forEachNavPoint(body) { navPoint ->
            if ((startDate == null || !navPoint.date.isBefore(startDate)) &&
                (endDate == null || !navPoint.date.isAfter(endDate))
            ) {
                candles.add(toCandle(navPoint))
            }
        }
        return candles
    }

    private fun forEachNavPoint(body: ByteArray, consumer: (NavPoint) -> Unit): Boolean {
        val marker = indexOf(body, NET_WORTH_MARKER.toByteArray(Charsets.UTF_8))
        if (marker < 0) {
            return false
        }
        val arrayStart = indexOf(body, OPEN_ARRAY, marker)
        val arrayEnd = if (arrayStart < 0) -1 else indexOf(body, SEMICOLON, arrayStart)
        if (arrayStart < 0 || arrayEnd <= arrayStart) {
            return false
        }
        return runCatching {
            ByteArrayInputStream(body, arrayStart, arrayEnd - arrayStart).use { stream ->
                objectMapper.createParser(stream).use { parser ->
                    if (parser.nextToken() != JsonToken.START_ARRAY) {
                        return@use false
                    }
                    while (true) {
                        val token = parser.nextToken() ?: return@use false
                        if (token == JsonToken.END_ARRAY) {
                            break
                        }
                        if (token == JsonToken.START_OBJECT) {
                            readNavPoint(parser)?.let(consumer)
                        } else {
                            parser.skipChildren()
                        }
                    }
                    true
                }
            }
        }.getOrDefault(false)
    }

    private fun readNavPoint(parser: JsonParser): NavPoint? {
        var epochMillis = 0L
        var nav = 0.0
        while (true) {
            val token = parser.nextToken() ?: return null
            if (token == JsonToken.END_OBJECT) {
                break
            }
            if (token != JsonToken.PROPERTY_NAME) {
                parser.skipChildren()
                continue
            }
            val fieldName = parser.currentName()
            val valueToken = parser.nextToken() ?: return null
            when (fieldName) {
                "x" -> epochMillis = longValue(parser, valueToken)
                "y" -> nav = doubleValue(parser, valueToken)
                else -> parser.skipChildren()
            }
        }
        if (epochMillis <= 0L || nav == 0.0) {
            return null
        }
        val date = Instant.ofEpochMilli(epochMillis).atZone(SHANGHAI).toLocalDate()
        return NavPoint(date, nav)
    }

    private fun longValue(parser: JsonParser, token: JsonToken): Long = when (token) {
        JsonToken.VALUE_NUMBER_INT -> parser.longValue
        JsonToken.VALUE_NUMBER_FLOAT -> parser.doubleValue.toLong()
        JsonToken.VALUE_STRING -> parser.getValueAsString("").toLongOrNull() ?: 0L
        else -> 0L.also { parser.skipChildren() }
    }

    private fun doubleValue(parser: JsonParser, token: JsonToken): Double = when (token) {
        JsonToken.VALUE_NUMBER_INT, JsonToken.VALUE_NUMBER_FLOAT -> parser.doubleValue
        JsonToken.VALUE_STRING -> parser.getValueAsString("").toDoubleOrNull() ?: 0.0
        else -> 0.0.also { parser.skipChildren() }
    }

    private data class NavPoint(
        val date: LocalDate,
        val nav: Double,
    )

    private data class LatestNavPoints(
        val previous: NavPoint?,
        val latest: NavPoint?,
    )

    /**
     * Extracts the JSON object passed to jsonpgz(...) and parses it. Returns null when the wrapper is
     * absent or the inner content is not valid JSON.
     */
    private fun readJsonpObject(body: String): JsonNode? {
        val start = body.indexOf('{')
        val end = body.lastIndexOf('}')
        if (start < 0 || end <= start) {
            return null
        }
        val json = body.substring(start, end + 1)
        return runCatching { objectMapper.readTree(json) }.getOrNull()
    }

    private fun readJsonpObject(body: ByteArray): JsonNode? {
        val start = indexOf(body, OPEN_OBJECT)
        val end = lastIndexOf(body, CLOSE_OBJECT)
        if (start !in 0..<end) {
            return null
        }
        return runCatching {
            ByteArrayInputStream(body, start, end - start + 1).use { stream ->
                objectMapper.readTree(stream)
            }
        }.getOrNull()
    }

    private fun extractContent(body: String): String? {
        val marker = body.indexOf(CONTENT_MARKER)
        if (marker < 0) {
            return null
        }
        val valueStart = marker + CONTENT_MARKER.length
        val valueEnd = body.indexOf('"', valueStart)
        if (valueEnd <= valueStart) {
            return null
        }
        return body.substring(valueStart, valueEnd)
    }

    private fun indexOf(body: ByteArray, value: Byte, start: Int = 0): Int {
        for (index in start until body.size) {
            if (body[index] == value) {
                return index
            }
        }
        return -1
    }

    private fun indexOf(body: ByteArray, value: ByteArray, start: Int = 0): Int {
        if (value.isEmpty()) {
            return start.coerceAtMost(body.size)
        }
        val lastStart = body.size - value.size
        for (index in start..lastStart) {
            var matches = true
            for (offset in value.indices) {
                if (body[index + offset] != value[offset]) {
                    matches = false
                    break
                }
            }
            if (matches) {
                return index
            }
        }
        return -1
    }

    private fun lastIndexOf(body: ByteArray, value: Byte): Int {
        for (index in body.lastIndex downTo 0) {
            if (body[index] == value) {
                return index
            }
        }
        return -1
    }

    private fun zeroQuote(code: String): Quote {
        return Quote(
            instrumentId = code,
            last = Money.of(0.0, CNY),
            changePercent = 0.0,
            timestamp = Instant.now(),
        )
    }

    companion object {
        private const val CNY = "CNY"
        private const val NET_WORTH_MARKER = "Data_netWorthTrend"
        private const val CONTENT_MARKER = "content:\""
        private const val OPEN_OBJECT: Byte = '{'.code.toByte()
        private const val CLOSE_OBJECT: Byte = '}'.code.toByte()
        private const val OPEN_ARRAY: Byte = '['.code.toByte()
        private const val SEMICOLON: Byte = ';'.code.toByte()
        private const val DAILY_NAV_MIN_COLUMNS = 4
        private const val PERCENT_SCALE = 100.0
        private val SHANGHAI: ZoneId = ZoneId.of("Asia/Shanghai")
    }
}
