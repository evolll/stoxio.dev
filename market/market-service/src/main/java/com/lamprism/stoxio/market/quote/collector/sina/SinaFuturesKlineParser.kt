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
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses Sina futures K-line JSONP payloads.
 *
 * @author RollW
 */
class SinaFuturesKlineParser(
    private val objectMapper: ObjectMapper,
) {

    fun parse(
        body: String,
        period: CandlePeriod = CandlePeriod.DAILY,
        zoneId: ZoneId = ZoneOffset.UTC,
    ): List<Candle> {
        val json = extractJsonArray(body)
        if (json.isEmpty()) {
            return emptyList()
        }
        val root = runCatching { objectMapper.readTree(json) }.getOrNull() ?: return emptyList()
        if (!root.isArray) {
            return emptyList()
        }
        return root.mapNotNull { node -> parseNode(node, period, zoneId) }
    }

    private fun parseNode(node: JsonNode, period: CandlePeriod, zoneId: ZoneId): Candle? {
        if (node.isArray) {
            return parseArrayNode(node, period, zoneId)
        }
        val barAt = parseBarAt(
            node.path("d").asString("").ifEmpty { node.path("date").asString("") },
            period,
            zoneId,
        )
            ?: return null
        val close = node.path("c").asString("").ifEmpty { node.path("close").asString("") }.toDoubleOrNull()
            ?: return null
        return Candle(
            barAt = barAt,
            open = Money.of(
                node.path("o").asString("").ifEmpty { node.path("open").asString("") }.toDoubleOrNull() ?: close, CNY
            ),
            high = Money.of(
                node.path("h").asString("").ifEmpty { node.path("high").asString("") }.toDoubleOrNull() ?: close, CNY
            ),
            low = Money.of(
                node.path("l").asString("").ifEmpty { node.path("low").asString("") }.toDoubleOrNull() ?: close, CNY
            ),
            close = Money.of(close, CNY),
            volume = node.path("v").asString("").ifEmpty { node.path("volume").asString("") }.toDoubleOrNull()?.toLong()
                ?: 0L,
            period = period,
        )
    }

    private fun parseArrayNode(node: JsonNode, period: CandlePeriod, zoneId: ZoneId): Candle? {
        if (node.size() < MIN_ARRAY_FIELDS) {
            return null
        }
        val barAt = parseBarAt(node[0].asString(""), period, zoneId) ?: return null
        val close = node[4].asString("").toDoubleOrNull() ?: return null
        return Candle(
            barAt = barAt,
            open = Money.of(node[1].asString("").toDoubleOrNull() ?: close, CNY),
            high = Money.of(node[2].asString("").toDoubleOrNull() ?: close, CNY),
            low = Money.of(node[3].asString("").toDoubleOrNull() ?: close, CNY),
            close = Money.of(close, CNY),
            volume = node[5].asString("").toDoubleOrNull()?.toLong() ?: 0L,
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
        // Sina futures minute bars use "yyyy-MM-dd HH:mm:ss"; ISO parsing is retained as a fallback.
        return runCatching { LocalDateTime.parse(value, DATE_TIME_FORMAT) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(value) }.getOrNull()
    }

    private fun extractJsonArray(body: String): String {
        val start = body.indexOf('[')
        val end = body.lastIndexOf(']')
        if (start < 0 || end <= start) {
            return ""
        }
        return body.substring(start, end + 1)
    }

    companion object {
        private val DATE_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        private const val CNY = "CNY"
        private const val MIN_ARRAY_FIELDS = 5
    }
}
