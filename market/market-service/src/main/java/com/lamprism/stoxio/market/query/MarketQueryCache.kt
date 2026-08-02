package com.lamprism.stoxio.market.query

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.github.benmanes.caffeine.cache.RemovalCause
import com.github.benmanes.caffeine.cache.RemovalListener
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.quote.Quote
import java.time.Duration
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/**
 * Owns the short-lived read caches used by [MarketQueryImpl].
 *
 * Candle ranges are indexed by their series so invalidation only visits ranges that can overlap the
 * newly stored bars. The index is kept in sync with Caffeine eviction and never becomes an unbounded
 * second cache.
 */
internal class MarketQueryCache {

    private val quoteCache: Cache<String, Quote> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofSeconds(QUOTE_CACHE_TTL_SECONDS))
        .maximumSize(QUOTE_CACHE_MAX_SIZE)
        .build()

    private val rangeKeysBySeries = ConcurrentHashMap<CandleSeriesKey, MutableSet<CandleRangeKey>>()

    private val rangeRemovalListener = RemovalListener<CandleRangeKey, List<Candle>> { key, _, cause ->
        if (key != null && cause != RemovalCause.REPLACED) {
            removeIndexedRange(key)
        }
    }

    private val rangeCandleCache: Cache<CandleRangeKey, List<Candle>> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(RANGE_CANDLE_CACHE_TTL_MINUTES))
        .maximumWeight(RANGE_CANDLE_CACHE_MAX_CANDLES)
        .weigher { _: CandleRangeKey, candles: List<Candle> -> candles.size.coerceAtLeast(1) }
        .removalListener(rangeRemovalListener)
        .build()

    fun getQuote(id: InstrumentId): Quote? {
        return quoteCache.getIfPresent(id.canonical)
    }

    fun putQuote(id: InstrumentId, quote: Quote) {
        quoteCache.put(id.canonical, quote)
    }

    fun getCandles(key: CandleRangeKey): List<Candle>? {
        return rangeCandleCache.getIfPresent(key)
    }

    fun putCandles(key: CandleRangeKey, candles: List<Candle>) {
        if (!isCacheable(candles)) {
            return
        }
        indexRange(key)
        rangeCandleCache.put(key, candles)
    }

    fun invalidateCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ) {
        val seriesKey = CandleSeriesKey(id.canonical, period, adjustmentBasis)
        val indexedRanges = rangeKeysBySeries[seriesKey] ?: return
        val overlappingRanges = indexedRanges.filter { key ->
            !key.endDate.isBefore(startDate) && !key.startDate.isAfter(endDate)
        }
        overlappingRanges.forEach(rangeCandleCache::invalidate)
    }

    private fun indexRange(key: CandleRangeKey) {
        rangeKeysBySeries.compute(seriesKeyOf(key)) { _, indexedRanges ->
            val ranges = indexedRanges ?: ConcurrentHashMap.newKeySet()
            ranges.add(key)
            ranges
        }
    }

    private fun removeIndexedRange(key: CandleRangeKey) {
        rangeKeysBySeries.computeIfPresent(seriesKeyOf(key)) { _, indexedRanges ->
            indexedRanges.remove(key)
            indexedRanges.takeUnless { it.isEmpty() }
        }
    }

    private fun seriesKeyOf(key: CandleRangeKey): CandleSeriesKey {
        return CandleSeriesKey(key.instrumentId, key.period, key.adjustmentBasis)
    }

    private fun isCacheable(candles: List<Candle>): Boolean {
        return candles.isNotEmpty() && candles.size <= MAX_CACHED_CANDLES_PER_RANGE
    }

    internal data class CandleRangeKey(
        val instrumentId: String,
        val period: CandlePeriod,
        val startDate: LocalDate,
        val endDate: LocalDate,
        val adjustmentBasis: CandleAdjustmentBasis,
    )

    private data class CandleSeriesKey(
        val instrumentId: String,
        val period: CandlePeriod,
        val adjustmentBasis: CandleAdjustmentBasis,
    )

    companion object {
        private const val QUOTE_CACHE_TTL_SECONDS = 45L
        private const val QUOTE_CACHE_MAX_SIZE = 5_000L
        private const val RANGE_CANDLE_CACHE_TTL_MINUTES = 5L
        private const val RANGE_CANDLE_CACHE_MAX_CANDLES = 25_000L
        private const val MAX_CACHED_CANDLES_PER_RANGE = 512
    }
}
