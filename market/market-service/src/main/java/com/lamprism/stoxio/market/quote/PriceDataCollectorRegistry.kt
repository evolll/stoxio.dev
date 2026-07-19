package com.lamprism.stoxio.market.quote

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import org.springframework.stereotype.Component

/**
 * Resolves the right price data collector for an instrument type and capability.
 *
 * A source may serve only part of the data for a type (for example Sina serves Hong Kong quotes but
 * not candles, while EastMoney serves Hong Kong candles), so quotes and candles are resolved
 * independently. Injecting every collector via Spring keeps source selection open for extension: a
 * new source registers as a bean and is picked up here without changing callers.
 *
 * Collectors are ordered by Spring's @Order annotation. Each collector's supportsQuote/supportsCandles
 * reflects its own health state, so the registry simply picks the first available one without
 * hardcoding any fallback logic.
 *
 * @author RollW
 */
@Component
class PriceDataCollectorRegistry(
    private val collectors: List<PriceDataCollector>,
) {

    fun quoteCollectors(id: InstrumentId): List<PriceDataCollector> {
        return collectors.filter { it.supportsQuote(id) }
    }

    fun candleCollectors(
        id: InstrumentId,
        period: CandlePeriod,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<PriceDataCollector> {
        return collectors.filter { it.supportsCandles(id, period, adjustmentBasis) }
    }
}
