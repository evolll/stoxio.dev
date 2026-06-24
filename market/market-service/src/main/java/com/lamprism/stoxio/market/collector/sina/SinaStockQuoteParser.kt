package com.lamprism.stoxio.market.collector.sina

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.Quote
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Parses Sina Finance realtime quote payloads for A-shares, indices, and US stocks.
 *
 * A-share/Index format (comma-separated):
 *   "name,open,prevClose,last,high,low,bid,ask,volume,amount,...,date,time,status"
 *   Indices 0-5: name, open, prevClose, last, high, low
 *
 * US stock format (gb_ prefix, comma-separated):
 *   "name,last,changePercent,datetime,change,open,high,low,52wHigh,52wLow,volume,..."
 *   Indices 0-1: name, last; 2: changePercent; 5: open; 6: high; 7: low
 *
 * @author RollW
 */
@Component
class SinaStockQuoteParser {

    fun parseCnQuote(code: String, body: String, currency: String): CollectedQuote? {
        val payload = extractPayload(body)
        if (payload.isEmpty()) {
            return null
        }
        val fields = payload.split(",")
        if (fields.size < CN_MIN_FIELDS) {
            return null
        }
        val name = fields[0].ifBlank { code }
        val open = fields[1].toDoubleOrNull() ?: 0.0
        val prevClose = fields[2].toDoubleOrNull() ?: 0.0
        val last = fields[3].toDoubleOrNull() ?: return null
        if (last == 0.0) {
            return null
        }
        val high = fields[4].toDoubleOrNull() ?: 0.0
        val low = fields[5].toDoubleOrNull() ?: 0.0
        val volume = fields[8].toLongOrNull()
        val changePercent = if (prevClose == 0.0) 0.0 else (last - prevClose) / prevClose * 100.0
        return CollectedQuote(
            quote = Quote(
                instrumentId = code,
                last = Money.of(last, currency),
                changePercent = changePercent,
                timestamp = Instant.now(),
                open = Money.of(open, currency),
                high = Money.of(high, currency),
                low = Money.of(low, currency),
                volume = volume,
            ),
            name = name,
        )
    }

    fun parseUsQuote(code: String, body: String): CollectedQuote? {
        val payload = extractPayload(body)
        if (payload.isEmpty()) {
            return null
        }
        val fields = payload.split(",")
        if (fields.size < US_MIN_FIELDS) {
            return null
        }
        val name = fields[0].ifBlank { code }
        val last = fields[1].toDoubleOrNull() ?: return null
        if (last == 0.0) {
            return null
        }
        val changePercent = fields[2].toDoubleOrNull() ?: 0.0
        val open = fields[5].toDoubleOrNull() ?: 0.0
        val high = fields[6].toDoubleOrNull() ?: 0.0
        val low = fields[7].toDoubleOrNull() ?: 0.0
        val volume = fields[10].toLongOrNull()
        return CollectedQuote(
            quote = Quote(
                instrumentId = code,
                last = Money.of(last, USD),
                changePercent = changePercent,
                timestamp = Instant.now(),
                open = Money.of(open, USD),
                high = Money.of(high, USD),
                low = Money.of(low, USD),
                volume = volume,
            ),
            name = name,
        )
    }

    private fun extractPayload(body: String): String {
        val start = body.indexOf('"')
        val end = body.lastIndexOf('"')
        if (start < 0 || end <= start) {
            return ""
        }
        return body.substring(start + 1, end)
    }

    companion object {
        private const val CN_MIN_FIELDS = 9
        private const val US_MIN_FIELDS = 11
        private const val USD = "USD"
    }
}
