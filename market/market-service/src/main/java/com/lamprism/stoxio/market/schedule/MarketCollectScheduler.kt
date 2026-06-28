package com.lamprism.stoxio.market.schedule

import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.collector.CollectorRegistry
import com.lamprism.stoxio.market.event.QuoteUpdatedEvent
import com.lamprism.stoxio.market.persistence.CandleEntity.Companion.toEntity
import com.lamprism.stoxio.market.persistence.CandleRepository
import com.lamprism.stoxio.market.persistence.CandleStoragePolicy
import com.lamprism.stoxio.market.persistence.InstrumentRepository
import com.lamprism.stoxio.market.persistence.QuoteEntity.Companion.toEntity
import com.lamprism.stoxio.market.persistence.QuoteRepository
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service

/**
 * Periodically refreshes stored quotes and daily bars for all user-selected instruments.
 *
 * Reads from the instrument table (populated via the watchlist API) and collects data for each
 * instrument using the collector that supports its type and capability. Only instruments the user
 * has explicitly added are collected, avoiding wasted upstream calls.
 *
 * Quotes and candles are resolved through separate collectors because a source may serve only one
 * capability for a type (for example Sina quotes vs EastMoney candles for Hong Kong). Stored rows
 * are keyed by the instrument's canonical id ("TYPE.code").
 *
 * @author RollW
 */
@Service
class MarketCollectScheduler(
    private val collectorRegistry: CollectorRegistry,
    private val instrumentRepository: InstrumentRepository,
    private val quoteRepository: QuoteRepository,
    private val candleRepository: CandleRepository,
    private val eventPublisher: ApplicationEventPublisher,
) {

    private val logger = LoggerFactory.getLogger(MarketCollectScheduler::class.java)

    /**
     * Collects a fresh quote and recent daily bars for every watched instrument.
     *
     * Quotes are refreshed per source in a single batch call (one `ulist.np` request for all EastMoney
     * instruments, one for forex, etc.) instead of one request per instrument, which is the main lever
     * for staying under EastMoney's rate limit. Candles have no batch endpoint, so they are fetched per
     * instrument but paced by the client-level rate limiter.
     *
     * Intentionally NOT @Transactional: it makes blocking upstream calls, and one transaction around
     * the whole run would stay open for its entire duration. Each repository save commits on its own
     * (Spring Data default), so the network work stays outside any transaction.
     */
    @Scheduled(cron = "0 0 9 * * ?")
    fun collect() {
        val instruments = instrumentRepository.findWatched()
            .map { it.code }
        if (instruments.isEmpty()) {
            return
        }
        collectQuotesBatched(instruments)
        collectCandles(instruments)
    }

    /**
     * Refreshes quotes grouped by the collector that serves each type, so each source issues one batch
     * request for all remaining instruments it supports. A source failure or missing row leaves that
     * instrument for the next collector, so scheduled refresh uses the same fallback chain as on-demand
     * reads without sacrificing batch requests.
     */
    private fun collectQuotesBatched(instruments: List<InstrumentId>) {
        val pending = LinkedHashMap<String, InstrumentId>()
        instruments.forEach { id -> pending[id.canonical] = id }
        val collectors = quoteCollectorsFor(instruments)
        for (collector in collectors) {
            val supported = pending.values.filter { id -> collector.supportsQuote(id.type, id.region) }
            if (supported.isEmpty()) {
                continue
            }
            val results = runCatching {
                collector.fetchQuotes(supported)
            }.onFailure { cause ->
                logger.warn("Failed to collect quotes for {} instruments via {}", supported.size, collector.sourceName, cause)
            }.getOrDefault(emptyMap())
            for ((canonical, result) in results) {
                val id = pending[canonical] ?: continue
                if (result.quote.last.amount.signum() == 0) {
                    continue
                }
                store(id, result)
                pending.remove(canonical)
            }
            if (pending.isEmpty()) {
                return
            }
        }
        if (pending.isNotEmpty()) {
            logger.warn("Quotes unavailable for {} instruments after trying fallback sources", pending.size)
        }
    }

    private fun quoteCollectorsFor(instruments: List<InstrumentId>): List<MarketDataCollector> {
        val collectors = LinkedHashMap<String, MarketDataCollector>()
        instruments.forEach { id ->
            collectorRegistry.quoteCollectors(id.type, id.region).forEach { collector ->
                collectors.putIfAbsent(collector.sourceName, collector)
            }
        }
        return collectors.values.toList()
    }

    /**
     * Collects daily bars per instrument (candles have no batch endpoint), isolating per-item
     * failures. Upstream pacing is handled by the client-level rate limiter, not here.
     */
    private fun collectCandles(instruments: List<InstrumentId>) {
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = instruments,
            label = { id -> "candles for ${id.canonical}" },
        ) { id ->
            val collectors = collectorRegistry.candleCollectors(id.type, id.region)
            for (collector in collectors) {
                val candles = runCatching {
                    collector.fetchDailyCandles(id, DAILY_CANDLE_LIMIT)
                }.onFailure { cause ->
                    logger.info(
                        "Daily candle source {} skipped for {}: {}",
                        collector.sourceName,
                        id.canonical,
                        cause.message,
                    )
                }.getOrDefault(emptyList())
                if (candles.isNotEmpty()) {
                    candles.forEach { candle -> storeCandle(id, candle) }
                    return@forEachIsolated
                }
            }
            logger.warn("Daily candles unavailable for {} after trying fallback sources", id.canonical)
        }
    }

    private fun store(id: InstrumentId, result: CollectedQuote) {
        val quote = result.quote
        val tradeDate = MarketRegion.tradeDateOf(id.region, quote.timestamp)
        quoteRepository.saveQuote(quote.toEntity(id, tradeDate))
        // The quote table stores no name; seed/upgrade the instrument's name from the parsed result so
        // the watchlist's instruments carry a real name rather than their bare code.
        instrumentRepository.upsertName(id, result.name)
        // Announce the fresh quote so price-cross alert tasks can evaluate their predicate for just
        // this instrument (no polling). Best effort: a listener failure must not break collection, and
        // the save above has already committed, so the event reflects stored state.
        runCatching { eventPublisher.publishEvent(QuoteUpdatedEvent(id.canonical, quote)) }
            .onFailure { logger.warn("Failed to publish quote update event for {}", id.canonical, it) }
    }

    private fun storeCandle(id: InstrumentId, candle: Candle) {
        if (!CandleStoragePolicy.shouldPersist(candle.period)) {
            return
        }
        candleRepository.saveCandle(candle.toEntity(id))
    }

    companion object {
        private const val DAILY_CANDLE_LIMIT = 120
    }
}
