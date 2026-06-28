package com.lamprism.stoxio.market.collector.forex.sina

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.Quote
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses Sina Finance forex quote and minute K-line payloads.
 *
 * @author RollW
 */
@Component
class SinaForexParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseQuote(code: String, body: String, currency: String): CollectedQuote? {
        val payload = extractQuotedPayload(body)
        if (payload.isEmpty()) {
            return null
        }
        // hq.sinajs.cn returns:
        // time,bid,ask,last,lot,prevClose,high,low,open,name,changePct,change,...
        val fields = payload.split(",")
        if (fields.size < QUOTE_MIN_FIELDS) {
            return null
        }
        val last = fields[3].toDoubleOrNull() ?: return null
        val previousClose = fields[5].toDoubleOrNull() ?: 0.0
        val open = fields[8].toDoubleOrNull() ?: last
        val high = fields[6].toDoubleOrNull() ?: last
        val low = fields[7].toDoubleOrNull() ?: last
        val changePercent = fields[10].toDoubleOrNull()
            ?: if (previousClose == 0.0) 0.0 else (last - previousClose) / previousClose * PERCENT_SCALE
        val name = fields[9].ifBlank { code }
        return CollectedQuote(
            quote = Quote(
                instrumentId = code,
                last = Money.of(last, currency),
                changePercent = changePercent,
                timestamp = Instant.now(),
                open = Money.of(open, currency),
                high = Money.of(high, currency),
                low = Money.of(low, currency),
            ),
            name = name,
        )
    }

    fun parseMinuteKline(body: String, currency: String, period: CandlePeriod): List<Candle> {
        val root = parseArray(body)
        if (root == null || !root.isArray) {
            return emptyList()
        }
        return root.mapNotNull { node -> parseMinuteNode(node, currency, period) }
    }

    private fun parseMinuteNode(node: JsonNode, currency: String, period: CandlePeriod): Candle? {
        // NewForexService.getMinKline returns JSONP with objects:
        // {"d":"2026-06-27 05:00:00","o":"6.8045","l":"6.8039","h":"6.8050","c":"6.8048"}.
        val dateTime = runCatching {
            LocalDateTime.parse(node.path("d").asString(""), DATE_TIME_FORMAT)
        }.getOrNull() ?: return null
        val close = node.path("c").asString("").toDoubleOrNull() ?: return null
        val open = node.path("o").asString("").toDoubleOrNull() ?: close
        val high = node.path("h").asString("").toDoubleOrNull() ?: close
        val low = node.path("l").asString("").toDoubleOrNull() ?: close
        return Candle(
            barAt = OffsetDateTime.of(dateTime, ZoneOffset.UTC),
            open = Money.of(open, currency),
            high = Money.of(high, currency),
            low = Money.of(low, currency),
            close = Money.of(close, currency),
            volume = 0L,
            period = period,
        )
    }

    private fun parseArray(body: String): JsonNode? {
        val json = extractJsonArray(body)
        if (json.isEmpty()) {
            return null
        }
        return runCatching { objectMapper.readTree(json) }.getOrNull()
    }

    private fun extractQuotedPayload(body: String): String {
        val start = body.indexOf('"')
        val end = body.lastIndexOf('"')
        if (start < 0 || end <= start) {
            return ""
        }
        return body.substring(start + 1, end)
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
        private const val QUOTE_MIN_FIELDS = 11
        private const val PERCENT_SCALE = 100.0
    }
}
