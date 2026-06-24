package com.lamprism.stoxio.market.collector.tencent

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.Quote
import com.lamprism.stoxio.market.collector.tencent.TencentQuoteParser.Companion.TIMESTAMP_PATTERN
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Parses the single-line quote payload from qt.gtimg.cn into a [Quote].
 *
 * The body looks like `v_sh600519="1~name~code~last~prevClose~open~...";`. After stripping the
 * `v_xxx="` prefix and the trailing `";`, the remaining content is split on `~`. The leading fields
 * have a stable position across markets:
 *
 * - [1] name
 * - [3] last price
 * - [4] previous close
 * - [5] open
 *
 * The change/high/low fields, however, sit at different absolute indices for A-shares versus HK and
 * US stocks. They are always located immediately after the timestamp field, so the timestamp is used
 * as an anchor: the four fields right after it are change amount, change percent, high, low. The
 * timestamp appears as 14 plain digits (`yyyyMMddHHmmss`, A-shares/indices), as
 * `yyyy/MM/dd HH:mm:ss` (HK), or as `yyyy-MM-dd HH:mm:ss` (US), all matched by [TIMESTAMP_PATTERN].
 *
 * The change percent field is already a percentage value (e.g. 1.58 means +1.58%), so it is used
 * verbatim. Parsing returns null on any structural problem so the caller can decide how to react.
 *
 * @author RollW
 */
@Component
class TencentQuoteParser {

    fun parseQuote(code: String, body: String, currency: String = DEFAULT_CURRENCY): CollectedQuote? {
        val fields = extractFields(body) ?: return null
        // Fields before the timestamp are positionally stable; the latest price must be present.
        if (fields.size <= MIN_LEADING_FIELDS) {
            return null
        }
        val last = fields[INDEX_LAST].toDoubleOrNull() ?: return null
        if (last == 0.0) {
            // A zero price means Tencent has no data for this symbol; treat it as a failed fallback.
            return null
        }
        val name = fields[INDEX_NAME].ifBlank { code }
        val open = fields[INDEX_OPEN].toDoubleOrNull()

        val anchor = findTimestampIndex(fields)
        // The change percent, high, and low live just after the timestamp; default gracefully when
        // the anchor or its trailing fields are missing rather than dropping the whole quote.
        val changePercent = anchor?.let { fields.getOrNull(it + OFFSET_CHANGE_PERCENT) }
            ?.toDoubleOrNull() ?: 0.0
        val high = anchor?.let { fields.getOrNull(it + OFFSET_HIGH) }?.toDoubleOrNull()
        val low = anchor?.let { fields.getOrNull(it + OFFSET_LOW) }?.toDoubleOrNull()

        return CollectedQuote(
            quote = Quote(
                instrumentId = code,
                last = Money.of(last, currency),
                changePercent = changePercent,
                timestamp = Instant.now(),
                open = open?.let { Money.of(it, currency) },
                high = high?.let { Money.of(it, currency) },
                low = low?.let { Money.of(it, currency) },
            ),
            name = name,
        )
    }

    /**
     * Strips the `v_xxx="..."` wrapper and splits the inner content on `~`. Returns null when the
     * body does not contain the expected quoted segment.
     */
    private fun extractFields(body: String): List<String>? {
        val start = body.indexOf('"')
        val end = body.lastIndexOf('"')
        if (start < 0 || end <= start) {
            return null
        }
        val inner = body.substring(start + 1, end)
        if (inner.isBlank()) {
            return null
        }
        return inner.split("~")
    }

    /**
     * Returns the index of the timestamp field, used as the anchor for change/high/low.
     */
    private fun findTimestampIndex(fields: List<String>): Int? {
        return fields.indexOfFirst { TIMESTAMP_PATTERN.matches(it) }.takeIf { it >= 0 }
    }

    companion object {
        private const val INDEX_NAME = 1
        private const val INDEX_LAST = 3
        private const val INDEX_OPEN = 5
        private const val MIN_LEADING_FIELDS = INDEX_OPEN
        private const val OFFSET_CHANGE_PERCENT = 2
        private const val OFFSET_HIGH = 3
        private const val OFFSET_LOW = 4

        // Matches 14-digit yyyyMMddHHmmss (A-shares/indices), yyyy/MM/dd HH:mm:ss (HK), or
        // yyyy-MM-dd HH:mm:ss (US).
        private const val DEFAULT_CURRENCY = "CNY"

        private val TIMESTAMP_PATTERN =
            Regex("""\d{14}|\d{4}[/-]\d{2}[/-]\d{2} \d{2}:\d{2}:\d{2}""")
    }
}
