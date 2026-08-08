package com.lamprism.stoxio.market.schedule

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketClosePolicy
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.candle.CollectedCandleWriter
import com.lamprism.stoxio.market.candle.coverage.DailyCandlePublicationCalendar
import com.lamprism.stoxio.market.candle.persistence.CandleRepository
import com.lamprism.stoxio.market.event.DailyInstrumentMetricPublisher
import com.lamprism.stoxio.market.event.QuoteUpdatedEvent
import com.lamprism.stoxio.market.instrument.WatchedInstrumentQuery
import com.lamprism.stoxio.market.quote.CollectedQuote
import com.lamprism.stoxio.market.quote.CollectedQuoteWriter
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.PriceDataCollectorRegistry
import com.lamprism.stoxio.market.quote.persistence.QuoteRepository
import java.time.Clock
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.PageRequest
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
    private val priceDataCollectorRegistry: PriceDataCollectorRegistry,
    private val watchedInstrumentQuery: WatchedInstrumentQuery,
    private val collectedQuoteWriter: CollectedQuoteWriter,
    private val collectedCandleWriter: CollectedCandleWriter,
    private val dailyInstrumentMetricPublisher: DailyInstrumentMetricPublisher,
    private val eventPublisher: ApplicationEventPublisher,
    private val quoteRepository: QuoteRepository,
    private val candleRepository: CandleRepository,
    private val marketClosePolicy: MarketClosePolicy,
    private val dailyCandlePublicationCalendar: DailyCandlePublicationCalendar,
    private val clock: Clock,
) : JobRunner, JobScheduleContributor {

    private val logger = LoggerFactory.getLogger(MarketCollectScheduler::class.java)

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Watched Market Collection",
        description = "Collects quotes and daily candles for watched instruments.",
    )

    override fun schedules(): List<JobScheduleDefinition> {
        return listOf(
            JobScheduleDefinition(
                definitionKey = DEFAULT_SCHEDULE_KEY,
                jobKey = JOB_KEY,
                trigger = JobTrigger(
                    type = JobTriggerType.CRON,
                    cron = DEFAULT_CRON,
                    zone = DEFAULT_ZONE,
                ),
                metadata = JobScheduleMetadata(
                    title = "Watched market collection",
                    description = "Daily quote and candle refresh for watched instruments.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        collect()
        return JobResult(summary = "Watched market collection completed.")
    }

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
    fun collect() {
        var pageNumber = 0
        while (true) {
            val page = watchedInstrumentQuery.watchedIds(PageRequest.of(pageNumber, COLLECTION_BATCH_SIZE))
            val instruments = page.content
            if (instruments.isNotEmpty()) {
                collectQuotesBatched(instruments)
                collectCandles(instruments)
            }
            if (!page.hasNext()) {
                return
            }
            pageNumber++
        }
    }

    /**
     * Refreshes quotes grouped by the collector that serves each type, so each source issues one batch
     * request for all remaining instruments it supports. A source failure or missing row leaves that
     * instrument for the next collector, so scheduled refresh uses the same fallback chain as on-demand
     * reads without sacrificing batch requests.
     */
    private fun collectQuotesBatched(instruments: List<InstrumentId>) {
        val pending = LinkedHashMap<String, InstrumentId>()
        val storedQuotes = quoteRepository.latestByCodes(instruments)
        instruments.forEach { id ->
            val stored = storedQuotes[id.canonical]
            if (stored == null || stored.last.signum() == 0 ||
                !marketClosePolicy.canReuseSnapshot(id, stored.tradeDate)
            ) {
                pending[id.canonical] = id
            }
        }
        if (pending.isEmpty()) {
            return
        }
        val collectors = quoteCollectorsFor(instruments)
        for (collector in collectors) {
            val supported = pending.values.filter { id -> collector.supportsQuote(id) }
            if (supported.isEmpty()) {
                continue
            }
            val results = runCatching {
                collector.fetchQuotes(supported)
            }.onFailure { cause ->
                logger.warn(
                    "Failed to collect quotes for {} instruments via {}",
                    supported.size,
                    collector.sourceName,
                    cause
                )
            }.getOrDefault(emptyMap())
            val collected = results.mapNotNull { (canonical, quote) ->
                val id = pending[canonical] ?: return@mapNotNull null
                if (quote.last.amount.signum() == 0) {
                    return@mapNotNull null
                }
                CollectedQuote(id, quote)
            }
            collectedQuoteWriter.saveAll(collected)
            collected.forEach { value ->
                runCatching { eventPublisher.publishEvent(QuoteUpdatedEvent(value.id.canonical, value.quote)) }
                    .onFailure {
                        logger.warn("Failed to publish quote update event for {}", value.id.canonical, it)
                    }
                pending.remove(value.id.canonical)
            }
            if (pending.isEmpty()) {
                return
            }
        }
        if (pending.isNotEmpty()) {
            logger.warn("Quotes unavailable for {} instruments after trying fallback sources", pending.size)
        }
    }

    private fun quoteCollectorsFor(instruments: List<InstrumentId>): List<PriceDataCollector> {
        val collectors = LinkedHashMap<String, PriceDataCollector>()
        instruments.forEach { id ->
            priceDataCollectorRegistry.quoteCollectors(id).forEach { collector ->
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
            val endDate = dailyCandlePublicationCalendar.latestExpectedDate(id, clock)
            val latestDate = candleRepository.recentByCode(
                id,
                1,
                CandleAdjustmentBasis.FORWARD_ADJUSTED,
            ).firstOrNull()?.barAt?.toLocalDate()
            if (latestDate != null && !latestDate.isBefore(endDate)) {
                return@forEachIsolated
            }
            val missingStart = latestDate?.plusDays(1) ?: endDate.minusDays(INITIAL_CANDLE_LOOKBACK_DAYS)
            val revisionStart = endDate.minusDays(CANDLE_REVISION_LOOKBACK_DAYS)
            val startDate = minOf(missingStart, revisionStart)
            val collectors = priceDataCollectorRegistry.candleCollectors(
                id,
                CandlePeriod.DAILY,
                CandleAdjustmentBasis.FORWARD_ADJUSTED,
            )
            for (collector in collectors) {
                val candles = runCatching {
                    collector.fetchCandles(
                        id,
                        CandlePeriod.DAILY,
                        startDate,
                        endDate,
                        CandleAdjustmentBasis.FORWARD_ADJUSTED,
                    )
                }.onFailure { cause ->
                    logger.debug(
                        "Daily candle source {} skipped for {}: {}",
                        collector.sourceName,
                        id.canonical,
                        cause.message,
                    )
                }.getOrDefault(emptyList())
                if (candles.isNotEmpty()) {
                    collectedCandleWriter.saveAll(id, candles)
                    candles.maxByOrNull(Candle::date)?.let { latest ->
                        runCatching { dailyInstrumentMetricPublisher.publish(id, latest.date) }
                            .onFailure { cause ->
                                logger.warn("Failed to publish daily instrument metrics for {}", id.canonical, cause)
                            }
                    }
                    return@forEachIsolated
                }
            }
            logger.warn("Daily candles unavailable for {} after trying fallback sources", id.canonical)
        }
    }

    companion object {
        private const val JOB_KEY = "market.collect.watched"
        private const val DEFAULT_SCHEDULE_KEY = "market.collect.watched.default"
        private const val DEFAULT_CRON = "0 0 9 * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
        private const val COLLECTION_BATCH_SIZE = 200
        private const val INITIAL_CANDLE_LOOKBACK_DAYS = 180L
        private const val CANDLE_REVISION_LOOKBACK_DAYS = 7L
    }
}
