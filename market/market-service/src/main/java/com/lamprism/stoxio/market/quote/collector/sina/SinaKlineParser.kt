package com.lamprism.stoxio.market.quote.collector.sina

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandlePeriod
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import tools.jackson.databind.ObjectMapper

/**
 * Parses Sina Finance K-line JSON responses into [Candle] lists.
 *
 * The response is a JSONP wrapper around a JSON array of objects:
 *   =([{"day":"2024-01-02","open":"17.90","high":"18.10","low":"17.80","close":"18.05","volume":"12345"}, ...])
 *
 * The JSONP wrapper (everything before the first '[' and after the last ']') is stripped before
 * parsing. Fields are string-typed in the JSON, so each is parsed individually.
 *
 * @author RollW
 */
class SinaKlineParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseKline(
        body: String,
        currency: String,
        period: CandlePeriod = CandlePeriod.DAILY,
        zoneId: ZoneId = ZoneOffset.UTC,
    ): List<Candle> {
        val json = extractJson(body)
        if (json.isEmpty()) {
            return emptyList()
        }
        val root = runCatching { objectMapper.readTree(json) }.getOrNull() ?: return emptyList()
        if (!root.isArray) {
            return emptyList()
        }
        return root.mapNotNull { node ->
            val barAt = parseBarAt(node.path("day").asString(""), period, zoneId) ?: return@mapNotNull null
            val open = node.path("open").asString("").toDoubleOrNull() ?: 0.0
            val high = node.path("high").asString("").toDoubleOrNull() ?: 0.0
            val low = node.path("low").asString("").toDoubleOrNull() ?: 0.0
            val close = node.path("close").asString("").toDoubleOrNull() ?: 0.0
            val volume = node.path("volume").asString("").toDoubleOrNull()?.toLong() ?: 0L
            Candle(
                barAt = barAt,
                open = Money.of(open, currency),
                high = Money.of(high, currency),
                low = Money.of(low, currency),
                close = Money.of(close, currency),
                volume = volume,
                period = period,
            )
        }
    }

    private fun parseBarAt(value: String, period: CandlePeriod, zoneId: ZoneId): OffsetDateTime? {
        if (period == CandlePeriod.DAILY || period == CandlePeriod.WEEKLY || period == CandlePeriod.MONTHLY) {
            return runCatching { LocalDate.parse(value).atStartOfDay().atOffset(ZoneOffset.UTC) }.getOrNull()
        }
        val dateTime = parseDateTime(value) ?: return null
        return dateTime.atZone(zoneId).toOffsetDateTime()
    }

    private fun parseDateTime(value: String): LocalDateTime? {
        // Sina minute bars use "yyyy-MM-dd HH:mm:ss"; ISO parsing is retained as a safe fallback.
        return runCatching { LocalDateTime.parse(value, DATE_TIME_FORMAT) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(value) }.getOrNull()
    }

    private fun extractJson(body: String): String {
        val start = body.indexOf('[')
        val end = body.lastIndexOf(']')
        if (start < 0 || end <= start) {
            return ""
        }
        return body.substring(start, end + 1)
    }

    companion object {
        private val DATE_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}
