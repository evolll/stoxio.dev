package com.lamprism.stoxio.market.collector.fund

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.Quote
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.jsoup.Jsoup
import org.springframework.stereotype.Component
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
@Component
class EastMoneyFundParser(
    private val objectMapper: ObjectMapper,
) {

    /**
     * Parses the JSONP estimate body into a [Quote] for [code].
     *
     * The latest NAV (dwjz) is the quote's last price so a fund returns a non-zero value where the
     * equities quote path returned zero. A blank or malformed body yields a zero quote.
     */
    fun parseQuote(code: String, body: String): CollectedQuote {
        val node = readJsonpObject(body) ?: return zeroQuote(code)
        val last = node.path("dwjz").asString("").toDoubleOrNull() ?: 0.0
        val changePercent = node.path("gszzl").asString("").toDoubleOrNull() ?: 0.0
        val name = node.path("name").asString("").ifEmpty { code }
        return CollectedQuote(
            quote = Quote(
                instrumentId = code,
                last = Money.of(last, CNY),
                changePercent = changePercent,
                timestamp = Instant.now(),
            ),
            name = name,
        )
    }

    /**
     * Parses the JSONP estimate body into a raw NAV snapshot for valuation, keeping the published
     * NAV, the intraday estimate and their date separate rather than collapsing them into one price.
     * Returns null when the body carries no usable published NAV.
     */
    fun parseNav(code: String, body: String): FundNavSnapshot? {
        val node = readJsonpObject(body) ?: return null
        val dwjz = node.path("dwjz").asString("").toDoubleOrNull() ?: return null
        val gsz = node.path("gsz").asString("").toDoubleOrNull()
        val gszzl = node.path("gszzl").asString("").toDoubleOrNull()
        val name = node.path("name").asString("").ifEmpty { code }
        val navDate = runCatching { LocalDate.parse(node.path("jzrq").asString("")) }.getOrNull()
        return FundNavSnapshot(
            name = name,
            dwjz = dwjz,
            gsz = gsz,
            gszzl = gszzl,
            navDate = navDate,
        )
    }

    /**
     * Parses the pingzhongdata body into NAV-history candles, oldest first.
     */
    fun parseNavHistory(body: String): List<Candle> {
        val array = readNetWorthTrend(body) ?: return emptyList()
        if (!array.isArray) {
            return emptyList()
        }
        return array.mapNotNull { point -> parseNavPoint(point) }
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

    private fun parseNavPoint(point: JsonNode): Candle? {
        val epochMillis = point.path("x").asLong(0L)
        if (epochMillis <= 0L) {
            return null
        }
        val nav = point.path("y").asDouble(0.0)
        if (nav == 0.0) {
            return null
        }
        val date = Instant.ofEpochMilli(epochMillis).atZone(SHANGHAI).toLocalDate()
        // A fund has no intraday OHLC, so the NAV stands in for every price field.
        return Candle(
            date = date,
            open = Money.of(nav, CNY),
            high = Money.of(nav, CNY),
            low = Money.of(nav, CNY),
            close = Money.of(nav, CNY),
            volume = 0L,
        )
    }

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

    /**
     * Extracts the Data_netWorthTrend array literal from the JavaScript body and parses it. The array
     * ends at the first semicolon after the assignment, so the substring up to it is valid JSON.
     */
    private fun readNetWorthTrend(body: String): JsonNode? {
        val marker = body.indexOf(NET_WORTH_MARKER)
        if (marker < 0) {
            return null
        }
        val arrayStart = body.indexOf('[', marker)
        if (arrayStart < 0) {
            return null
        }
        val arrayEnd = body.indexOf(';', arrayStart)
        if (arrayEnd < 0) {
            return null
        }
        val json = body.substring(arrayStart, arrayEnd)
        return runCatching { objectMapper.readTree(json) }.getOrNull()
    }

    private fun zeroQuote(code: String): CollectedQuote {
        return CollectedQuote(
            quote = Quote(
                instrumentId = code,
                last = Money.of(0.0, CNY),
                changePercent = 0.0,
                timestamp = Instant.now(),
            ),
            name = code,
        )
    }

    companion object {
        private const val CNY = "CNY"
        private const val NET_WORTH_MARKER = "Data_netWorthTrend"
        private const val CONTENT_MARKER = "content:\""
        private const val DAILY_NAV_MIN_COLUMNS = 4
        private val SHANGHAI: ZoneId = ZoneId.of("Asia/Shanghai")
    }
}
