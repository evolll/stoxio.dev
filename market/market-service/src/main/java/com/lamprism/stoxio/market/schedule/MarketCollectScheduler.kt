package com.lamprism.stoxio.market.schedule

import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.collector.CollectorRegistry
import com.lamprism.stoxio.market.event.QuoteUpdatedEvent
import com.lamprism.stoxio.market.persistence.CandleEntity.Companion.toEntity
import com.lamprism.stoxio.market.persistence.CandleRepository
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
    @Scheduled(cron = "\${market.collect.cron:0 0 9 * * ?}")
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
     * request for all of its instruments. A group whose source is unavailable is isolated and skipped.
     */
    private fun collectQuotesBatched(instruments: List<InstrumentId>) {
        val byCollector = instruments
            .groupBy { id -> runCatching { collectorRegistry.quoteCollector(id.type, id.region) }.getOrNull() }
            .filterKeys { it != null }
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = byCollector.entries,
            label = { (collector, ids) -> "quotes for ${ids.size} instruments via ${collector?.sourceName}" },
        ) { (collector, ids) ->
            collector!!.fetchQuotes(ids).forEach { (canonical, result) ->
                store(InstrumentId.parse(canonical), result)
            }
        }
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
            val collector = collectorRegistry.candleCollector(id.type, id.region)
            collector.fetchDailyCandles(id, DAILY_CANDLE_LIMIT).forEach { candle ->
                storeCandle(id, candle)
            }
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
        candleRepository.saveCandle(candle.toEntity(id))
    }

    companion object {
        private const val DAILY_CANDLE_LIMIT = 120
    }
}
