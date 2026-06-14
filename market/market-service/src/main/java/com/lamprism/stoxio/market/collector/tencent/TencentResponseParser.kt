package com.lamprism.stoxio.market.collector.tencent

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Candle
import java.time.LocalDate
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses Tencent Finance API responses into domain objects.
 *
 * K-line format: `["date","open","close","high","low","volume",{},...]`
 * Fields at indices: 0=date, 1=open, 2=close, 3=high, 4=low, 5=volume
 *
 * @author RollW
 */
@Component
class TencentResponseParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseDailyKline(body: String, symbol: String, currency: String = DEFAULT_CURRENCY): List<Candle> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyList()
        val symbolData = root.path("data").path(symbol)
        // Try qfqday (前复权) first, then day (不复权)
        val klines = symbolData.path("qfqday").let {
            if (it.isArray && !it.isEmpty) it else symbolData.path("day")
        }
        if (!klines.isArray) {
            return emptyList()
        }

        return klines.mapNotNull { node ->
            if (!node.isArray || node.size() < 6) return@mapNotNull null
            val dateStr = node[0].asString("")
            val date = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: return@mapNotNull null
            val open = parseDouble(node[1])
            val close = parseDouble(node[2])
            val high = parseDouble(node[3])
            val low = parseDouble(node[4])
            val volume = parseLong(node[5])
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

    /**
     * Reads a numeric field that Tencent encodes as a string, defaulting to zero on a missing or
     * unparseable value so one bad field does not drop the whole bar.
     */
    private fun parseDouble(node: JsonNode): Double {
        return node.asString("").toDoubleOrNull() ?: 0.0
    }

    /**
     * Reads volume, which Tencent encodes as a decimal string such as "16780815.00". A plain long
     * coercion rejects the decimal point, so the value is parsed as a double first and then floored.
     */
    private fun parseLong(node: JsonNode): Long {
        return node.asString("").toDoubleOrNull()?.toLong() ?: 0L
    }

    companion object {
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
