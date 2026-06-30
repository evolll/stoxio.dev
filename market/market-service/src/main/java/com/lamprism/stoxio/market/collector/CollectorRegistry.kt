package com.lamprism.stoxio.market.collector

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.CandleAdjustmentBasis
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import org.springframework.stereotype.Component

/**
 * Resolves the right [MarketDataCollector] for an instrument type and capability.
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
class CollectorRegistry(
    private val collectors: List<MarketDataCollector>,
) {

    fun quoteCollector(id: InstrumentId): MarketDataCollector {
        return collectors.firstOrNull { it.supportsQuote(id) }
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    fun candleCollector(id: InstrumentId): MarketDataCollector {
        return collectors.firstOrNull { it.supportsCandles(id) }
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    fun candleCollector(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): MarketDataCollector {
        return collectors.firstOrNull { it.supportsCandles(id, adjustmentBasis) }
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    fun quoteCollectors(id: InstrumentId): List<MarketDataCollector> {
        return collectors.filter { it.supportsQuote(id) }
    }

    fun candleCollectors(id: InstrumentId): List<MarketDataCollector> {
        return collectors.filter { it.supportsCandles(id) }
    }

    fun candleCollectors(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): List<MarketDataCollector> {
        return collectors.filter { it.supportsCandles(id, adjustmentBasis) }
    }
}
