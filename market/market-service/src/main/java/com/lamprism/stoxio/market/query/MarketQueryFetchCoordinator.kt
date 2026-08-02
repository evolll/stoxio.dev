package com.lamprism.stoxio.market.query

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.market.query.MarketQueryCache.CandleRangeKey
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Coalesces concurrent market-data fetches, including exact candle ranges for every period, and
 * bounds daily candle backfills.
 *
 * The coordinator owns all in-flight state so the query facade only describes the work to perform.
 * Successful and failed fetches are removed before this object returns, keeping the state bounded by
 * currently active requests.
 */
internal class MarketQueryFetchCoordinator {

    private val quoteFetches = ConcurrentHashMap<String, CompletableFuture<Quote?>>()
    private val candleFetches = ConcurrentHashMap<CandleRangeKey, CompletableFuture<List<Candle>>>()
    private val dailyCandleFetches = ConcurrentHashMap<DailyCandleFetchKey, CompletableFuture<Unit>>()
    private val dailyCandleFetchPermits = Semaphore(MAX_CONCURRENT_DAILY_CANDLE_FETCHES, true)

    fun fetchQuote(id: InstrumentId, fetcher: () -> Quote?): Quote? {
        val leader = CompletableFuture<Quote?>()
        val activeFetch = quoteFetches.putIfAbsent(id.canonical, leader)
        if (activeFetch != null) {
            return awaitQuoteFetch(activeFetch)
        }
        try {
            val fetched = fetcher()
            leader.complete(fetched)
            return fetched
        } catch (cause: Throwable) {
            leader.completeExceptionally(cause)
            throw cause
        } finally {
            quoteFetches.remove(id.canonical, leader)
        }
    }

    fun fetchQuotes(
        ids: List<InstrumentId>,
        fetcher: (List<InstrumentId>) -> Map<String, Quote>,
    ): Map<String, Quote> {
        val uniqueIds = ids.distinctBy { it.canonical }
        if (uniqueIds.isEmpty()) {
            return emptyMap()
        }

        val futures = linkedMapOf<String, CompletableFuture<Quote?>>()
        val leaders = linkedMapOf<String, QuoteFetchLeader>()
        for (id in uniqueIds) {
            val leader = CompletableFuture<Quote?>()
            val activeFetch = quoteFetches.putIfAbsent(id.canonical, leader)
            if (activeFetch == null) {
                leaders[id.canonical] = QuoteFetchLeader(id, leader)
                futures[id.canonical] = leader
            } else {
                futures[id.canonical] = activeFetch
            }
        }
        if (leaders.isNotEmpty()) {
            completeBatchQuoteFetches(leaders, fetcher)
        }

        val result = linkedMapOf<String, Quote>()
        for (id in uniqueIds) {
            val quote = awaitQuoteFetch(futures.getValue(id.canonical))
            if (quote != null) {
                result[id.canonical] = quote
            }
        }
        return result
    }

    fun fetchCandles(key: CandleRangeKey, fetcher: () -> List<Candle>): List<Candle> {
        val leader = CompletableFuture<List<Candle>>()
        val activeFetch = candleFetches.putIfAbsent(key, leader)
        if (activeFetch != null) {
            return awaitCandleFetch(activeFetch)
        }
        try {
            val fetched = fetcher()
            leader.complete(fetched)
            return fetched
        } catch (cause: Throwable) {
            leader.completeExceptionally(cause)
            throw cause
        } finally {
            candleFetches.remove(key, leader)
        }
    }

    fun fetchDailyCandles(
        id: InstrumentId,
        adjustmentBasis: CandleAdjustmentBasis,
        fetcher: () -> Unit,
    ): Boolean {
        val key = DailyCandleFetchKey(id.canonical, adjustmentBasis)
        val leader = CompletableFuture<Unit>()
        val activeFetch = dailyCandleFetches.putIfAbsent(key, leader)
        if (activeFetch != null) {
            awaitDailyCandleFetch(activeFetch)
            return false
        }
        try {
            if (!dailyCandleFetchPermits.tryAcquire()) {
                throw StoxioException(MarketErrorCode.ERROR_MARKET_DATA_NOT_FOUND)
            }
            try {
                fetcher()
            } finally {
                dailyCandleFetchPermits.release()
            }
            leader.complete(Unit)
            return true
        } catch (cause: Throwable) {
            leader.completeExceptionally(cause)
            throw cause
        } finally {
            dailyCandleFetches.remove(key, leader)
        }
    }

    private fun completeBatchQuoteFetches(
        leaders: Map<String, QuoteFetchLeader>,
        fetcher: (List<InstrumentId>) -> Map<String, Quote>,
    ) {
        try {
            val fetched = fetcher(leaders.values.map { leader -> leader.id })
            leaders.forEach { (canonicalId, leader) ->
                leader.future.complete(fetched[canonicalId])
            }
        } catch (cause: Throwable) {
            leaders.values.forEach { leader -> leader.future.completeExceptionally(cause) }
            throw cause
        } finally {
            leaders.forEach { (canonicalId, leader) ->
                quoteFetches.remove(canonicalId, leader.future)
            }
        }
    }

    private fun awaitQuoteFetch(fetch: CompletableFuture<Quote?>): Quote? {
        try {
            return fetch.get(QUOTE_FETCH_WAIT_SECONDS, TimeUnit.SECONDS)
        } catch (cause: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IllegalStateException("Interrupted while waiting for a quote fetch.", cause)
        } catch (_: TimeoutException) {
            return null
        } catch (cause: ExecutionException) {
            throw cause.cause ?: cause
        }
    }

    private fun awaitCandleFetch(fetch: CompletableFuture<List<Candle>>): List<Candle> {
        try {
            return fetch.get(CANDLE_FETCH_WAIT_SECONDS, TimeUnit.SECONDS)
        } catch (cause: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IllegalStateException("Interrupted while waiting for a candle fetch.", cause)
        } catch (_: TimeoutException) {
            throw StoxioException(MarketErrorCode.ERROR_MARKET_DATA_NOT_FOUND)
        } catch (cause: ExecutionException) {
            throw cause.cause ?: cause
        }
    }

    private fun awaitDailyCandleFetch(fetch: CompletableFuture<Unit>) {
        try {
            fetch.get(DAILY_CANDLE_FETCH_WAIT_SECONDS, TimeUnit.SECONDS)
        } catch (cause: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IllegalStateException("Interrupted while waiting for a daily candle fetch.", cause)
        } catch (_: TimeoutException) {
            throw StoxioException(MarketErrorCode.ERROR_MARKET_DATA_NOT_FOUND)
        } catch (cause: ExecutionException) {
            throw cause.cause ?: cause
        }
    }

    private data class QuoteFetchLeader(
        val id: InstrumentId,
        val future: CompletableFuture<Quote?>,
    )

    private data class DailyCandleFetchKey(
        val instrumentId: String,
        val adjustmentBasis: CandleAdjustmentBasis,
    )

    companion object {
        private const val MAX_CONCURRENT_DAILY_CANDLE_FETCHES = 2
        private const val DAILY_CANDLE_FETCH_WAIT_SECONDS = 30L
        private const val CANDLE_FETCH_WAIT_SECONDS = 30L
        private const val QUOTE_FETCH_WAIT_SECONDS = 30L
    }
}
