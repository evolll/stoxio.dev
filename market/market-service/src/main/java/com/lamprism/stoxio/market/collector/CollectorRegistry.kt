package com.lamprism.stoxio.market.collector

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.CandleAdjustmentBasis
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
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

    fun quoteCollector(type: InstrumentType, region: Region): MarketDataCollector {
        return collectors.firstOrNull { it.supportsQuote(type, region) }
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    fun candleCollector(type: InstrumentType, region: Region): MarketDataCollector {
        return collectors.firstOrNull { it.supportsCandles(type, region) }
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    fun candleCollector(
        type: InstrumentType,
        region: Region,
        adjustmentBasis: CandleAdjustmentBasis,
    ): MarketDataCollector {
        return collectors.firstOrNull { it.supportsCandles(type, region, adjustmentBasis) }
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    fun quoteCollectors(type: InstrumentType, region: Region): List<MarketDataCollector> {
        return collectors.filter { it.supportsQuote(type, region) }
    }

    fun candleCollectors(type: InstrumentType, region: Region): List<MarketDataCollector> {
        return collectors.filter { it.supportsCandles(type, region) }
    }

    fun candleCollectors(
        type: InstrumentType,
        region: Region,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<MarketDataCollector> {
        return collectors.filter { it.supportsCandles(type, region, adjustmentBasis) }
    }
}
