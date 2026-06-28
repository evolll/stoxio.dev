package com.lamprism.stoxio.market.collector.yahoo

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.Quote
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Translates the Yahoo Finance chart JSON into a unified [Quote] and [Candle] list.
 *
 * The payload nests everything under `chart.result[0]`: `meta` carries the snapshot (regular market
 * price, previous close, currency, exchange timezone), while `timestamp[]` aligns positionally with
 * the parallel arrays in `indicators.quote[0]` (`open/high/low/close/volume`). Yahoo emits nulls for
 * bars with no trade (holidays, halts), so each bar is validated and skipped when its close is
 * missing rather than persisting a zero. The currency is read from the payload so crypto (USD),
 * indices and US stocks each carry their real currency.
 *
 * @author RollW
 */
@Component
class YahooChartParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseQuote(code: String, body: String): CollectedQuote? {
        val meta = resultMeta(body) ?: return null
        val last = meta.path("regularMarketPrice").asDouble(0.0)
        if (last == 0.0) {
            return null
        }
        val currency = meta.path("currency").asString(DEFAULT_CURRENCY).ifEmpty { DEFAULT_CURRENCY }
        val prevClose = meta.path("chartPreviousClose").asDouble(
            meta.path("previousClose").asDouble(0.0),
        )
        val changePercent = if (prevClose != 0.0) {
            (last - prevClose) / prevClose * PERCENT_SCALE
        } else {
            0.0
        }
        val timestamp = meta.path("regularMarketTime").asLong(0L)
            .takeIf { it > 0 }
            ?.let { Instant.ofEpochSecond(it) }
            ?: Instant.now()
        val name = meta.path("longName").asString("")
            .ifEmpty { meta.path("shortName").asString("") }
            .ifEmpty { code }
        return CollectedQuote(
            quote = Quote(
                instrumentId = code,
                last = Money.of(last, currency),
                changePercent = changePercent,
                timestamp = timestamp,
                open = meta.path("regularMarketOpen").asDouble(0.0).toMoneyOrNull(currency),
                high = meta.path("regularMarketDayHigh").asDouble(0.0).toMoneyOrNull(currency),
                low = meta.path("regularMarketDayLow").asDouble(0.0).toMoneyOrNull(currency),
                volume = meta.path("regularMarketVolume").asLong(0L).takeIf { it > 0 },
            ),
            name = name,
        )
    }

    fun parseCandles(body: String, period: CandlePeriod): List<Candle> {
        val result = result(body) ?: return emptyList()
        val meta = result.path("meta")
        val currency = meta.path("currency").asString(DEFAULT_CURRENCY).ifEmpty { DEFAULT_CURRENCY }
        val zone = meta.path("exchangeTimezoneName").asString("").let { name ->
            runCatching { ZoneId.of(name) }.getOrDefault(ZoneOffset.UTC)
        }
        val timestamps = result.path("timestamp")
        if (!timestamps.isArray || timestamps.isEmpty) {
            return emptyList()
        }
        val quote = result.path("indicators").path("quote").firstOrNull() ?: return emptyList()
        val opens = quote.path("open")
        val highs = quote.path("high")
        val lows = quote.path("low")
        val closes = quote.path("close")
        val volumes = quote.path("volume")
        val candles = ArrayList<Candle>(timestamps.size())
        for (i in 0 until timestamps.size()) {
            val close = closes.path(i).takeIf { it.isNumber }?.asDouble() ?: continue
            if (close == 0.0) {
                continue
            }
            val zonedBarAt = Instant.ofEpochSecond(timestamps.path(i).asLong(0L)).atZone(zone)
            val barAt = if (period == CandlePeriod.DAILY ||
                period == CandlePeriod.WEEKLY ||
                period == CandlePeriod.MONTHLY
            ) {
                zonedBarAt.toLocalDate().atStartOfDay().atOffset(ZoneOffset.UTC)
            } else {
                zonedBarAt.toOffsetDateTime()
            }
            candles.add(
                Candle(
                    barAt = barAt,
                    open = Money.of(opens.path(i).asDouble(close), currency),
                    high = Money.of(highs.path(i).asDouble(close), currency),
                    low = Money.of(lows.path(i).asDouble(close), currency),
                    close = Money.of(close, currency),
                    volume = volumes.path(i).asLong(0L),
                    period = period,
                ),
            )
        }
        return candles
    }

    private fun resultMeta(body: String): JsonNode? {
        val meta = result(body)?.path("meta")
        return if (meta != null && !meta.isMissingNode) meta else null
    }

    private fun result(body: String): JsonNode? {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return null
        val result = root.path("chart").path("result").firstOrNull() ?: return null
        return result.takeUnless { it.isMissingNode }
    }

    private fun Double.toMoneyOrNull(currency: String): Money? =
        if (this == 0.0) null else Money.of(this, currency)

    companion object {
        private const val DEFAULT_CURRENCY = "USD"
        private const val PERCENT_SCALE = 100.0
    }
}
