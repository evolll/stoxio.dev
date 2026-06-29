package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.Quote
import com.lamprism.stoxio.market.Region
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Builds JSON-ready market card data for snapshot fetchers.
 *
 * @author RollW
 */
@Component
class MarketSnapshotDataFactory(
    private val marketQuery: MarketQuery,
    private val objectMapper: ObjectMapper,
) {

    fun instrumentData(instrumentId: InstrumentId, candleLimit: Int): Map<String, Any?> {
        return mapOf(
            "instrumentId" to instrumentId.canonical,
            "instrument" to marketQuery.findInstrument(instrumentId)?.let { instrumentData(it) },
            "quote" to quote(instrumentId),
            "candles" to candles(instrumentId, candleLimit),
        )
    }

    fun candles(instrumentId: InstrumentId, limit: Int): List<Map<String, Any?>> {
        if (limit <= 0) {
            return emptyList()
        }
        val candles = if (instrumentId.region == Region.CN) {
            marketQuery.dailyCandles(instrumentId, limit)
        } else {
            marketQuery.fetchDailyCandlesOnDemand(instrumentId, limit)
        }
        return candles.map { candleData(it) }
    }

    fun quote(instrumentId: InstrumentId): Map<String, Any?>? {
        val quote = if (instrumentId.region == Region.CN) {
            marketQuery.latestQuote(instrumentId)
        } else {
            marketQuery.fetchQuoteOnDemand(instrumentId)
        }
        return quote?.let { quoteData(it) }
    }

    fun toJson(value: Any): String = objectMapper.writeValueAsString(value)

    private fun instrumentData(instrument: Instrument): Map<String, Any?> = mapOf(
        "id" to instrument.id,
        "code" to instrument.code,
        "name" to instrument.name,
        "type" to instrument.type.name,
        "region" to instrument.region.name,
        "currency" to instrument.currency,
    )

    private fun quoteData(quote: Quote): Map<String, Any?> = mapOf(
        "instrumentId" to quote.instrumentId,
        "last" to quote.last,
        "changePercent" to quote.changePercent,
        "timestamp" to quote.timestamp,
    )

    private fun candleData(candle: Candle): Map<String, Any?> = mapOf(
        "date" to candle.date,
        "open" to candle.open.amount.toDouble(),
        "high" to candle.high.amount.toDouble(),
        "low" to candle.low.amount.toDouble(),
        "close" to candle.close.amount.toDouble(),
        "volume" to candle.volume,
        "currency" to candle.close.currency,
    )
}
