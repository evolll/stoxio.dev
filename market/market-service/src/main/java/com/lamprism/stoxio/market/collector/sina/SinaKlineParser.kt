package com.lamprism.stoxio.market.collector.sina

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Candle
import java.time.LocalDate
import org.springframework.stereotype.Component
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
@Component
class SinaKlineParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseKline(body: String, currency: String): List<Candle> {
        val json = extractJson(body)
        if (json.isEmpty()) {
            return emptyList()
        }
        val root = runCatching { objectMapper.readTree(json) }.getOrNull() ?: return emptyList()
        if (!root.isArray) {
            return emptyList()
        }
        return root.mapNotNull { node ->
            val dateStr = node.path("day").asString("")
            val date = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: return@mapNotNull null
            val open = node.path("open").asString("").toDoubleOrNull() ?: 0.0
            val high = node.path("high").asString("").toDoubleOrNull() ?: 0.0
            val low = node.path("low").asString("").toDoubleOrNull() ?: 0.0
            val close = node.path("close").asString("").toDoubleOrNull() ?: 0.0
            val volume = node.path("volume").asString("").toDoubleOrNull()?.toLong() ?: 0L
            Candle(
                date = date,
                open = Money.of(open, currency),
                high = Money.of(high, currency),
                low = Money.of(low, currency),
                close = Money.of(close, currency),
                volume = volume,
            )
        }
    }

    private fun extractJson(body: String): String {
        val start = body.indexOf('[')
        val end = body.lastIndexOf(']')
        if (start < 0 || end <= start) {
            return ""
        }
        return body.substring(start, end + 1)
    }
}
