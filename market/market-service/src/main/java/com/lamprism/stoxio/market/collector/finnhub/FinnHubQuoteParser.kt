package com.lamprism.stoxio.market.collector.finnhub

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Quote
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Translates FinnHub `/quote` JSON into a unified [Quote].
 *
 * The payload is a flat object with single-letter fields: `c` current, `d` change, `dp` percent
 * change, `h` high, `l` low, `o` open, `pc` previous close, `t` UNIX-seconds timestamp. FinnHub US
 * quotes are always in USD. Parsing is defensive: a missing or zero current price yields null so the
 * caller can fall through to the next source rather than persisting a dead snapshot.
 *
 * @author RollW
 */
@Component
class FinnHubQuoteParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseQuote(symbol: String, body: String): Quote? {
        val node = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return null
        val current = node.path("c").asDouble(0.0)
        if (current == 0.0) {
            return null
        }
        val timestamp = node.path("t").asLong(0L)
            .takeIf { it > 0 }
            ?.let { OffsetDateTime.ofInstant(Instant.ofEpochSecond(it), ZoneOffset.UTC) }
            ?: OffsetDateTime.now()
        return Quote(
            instrumentId = symbol,
            name = symbol,
            last = Money.of(current, CURRENCY),
            changePercent = node.path("dp").asDouble(0.0),
            timestamp = timestamp,
            open = node.path("o").asDouble(0.0).toMoneyOrNull(),
            high = node.path("h").asDouble(0.0).toMoneyOrNull(),
            low = node.path("l").asDouble(0.0).toMoneyOrNull(),
        )
    }

    private fun Double.toMoneyOrNull(): Money? =
        if (this == 0.0) null else Money.of(this, CURRENCY)

    companion object {
        private const val CURRENCY = "USD"
    }
}
