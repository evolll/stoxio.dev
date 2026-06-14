package com.lamprism.stoxio.market.query

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.common.data.ResourceIdGenerator
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.DailyChange
import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentDiscovery
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.Quote
import com.lamprism.stoxio.market.collector.CollectorRegistry
import com.lamprism.stoxio.market.persistence.CandleEntity
import com.lamprism.stoxio.market.persistence.CandleEntity.Companion.toEntity
import com.lamprism.stoxio.market.persistence.CandleRepository
import com.lamprism.stoxio.market.persistence.CandleResourceKind
import com.lamprism.stoxio.market.persistence.InstrumentEntity.Companion.toEntity
import com.lamprism.stoxio.market.persistence.InstrumentRepository
import com.lamprism.stoxio.market.persistence.QuoteEntity.Companion.toEntity
import com.lamprism.stoxio.market.persistence.QuoteRepository
import com.lamprism.stoxio.market.persistence.QuoteResourceKind
import java.math.BigDecimal
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Read-side market API backed by persisted data with real-time fallback.
 *
 * Reads from the database first for speed. On a miss (or a stale zero-price snapshot) it falls back
 * to the upstream collector and persists the result so the next read hits storage. This closes the
 * gap where an on-demand lookup of a never-collected instrument returned nothing.
 *
 * Inputs are resolved to a typed [InstrumentId] before any collector call, so the collector is
 * selected deterministically instead of being guessed by trying every type. Storage rows are keyed
 * by the canonical id ("TYPE.code"), so the same key serves lookup and persistence. Resolution
 * accepts either a canonical id or a bare code paired with the type stored on the instrument row.
 *
 * @author RollW
 */
@Service
class MarketQueryImpl(
    private val quoteRepository: QuoteRepository,
    private val candleRepository: CandleRepository,
    private val instrumentRepository: InstrumentRepository,
    private val collectorRegistry: CollectorRegistry,
    private val instrumentDiscovery: InstrumentDiscovery,
    private val resourceIdGenerator: ResourceIdGenerator,
) : MarketQuery {

    // Short-lived read caches in front of the database, keyed by canonical id. They absorb the
    // bursty repeated reads an agent turn or a dashboard render produces without hitting Postgres
    // every time; the database stays the durable layer and these only front reads. Keys are based on
    // id.canonical, so every InstrumentType (STOCK/CURRENCY/FUND/INDEX/ETF/BOND/FUTURES) is covered by
    // the same caches without per-type branching.
    private val quoteCache: Cache<String, Quote> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofSeconds(QUOTE_CACHE_TTL_SECONDS))
        .maximumSize(CACHE_MAX_SIZE)
        .build()

    private val candleSeriesCache: Cache<String, List<Candle>> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(CANDLE_CACHE_TTL_MINUTES))
        .maximumSize(CACHE_MAX_SIZE)
        .build()

    // Recent daily-bar series keyed by "canonical#limit", fronting dailyCandles/dailyChanges and the
    // on-demand daily fetch (which previously hit the upstream on every call).
    private val dailyCandlesCache: Cache<String, List<Candle>> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(CANDLE_CACHE_TTL_MINUTES))
        .maximumSize(CACHE_MAX_SIZE)
        .build()

    // Period/range candle queries (weekly/monthly/intraday or an explicit date range) keyed by
    // "canonical#klt#start#end". These bypass the durable daily series and previously hit the upstream
    // every time, so a short TTL absorbs repeated chart renders of the same window.
    private val rangeCandleCache: Cache<String, List<Candle>> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(RANGE_CANDLE_CACHE_TTL_MINUTES))
        .maximumSize(CACHE_MAX_SIZE)
        .build()

    // Historical closing price keyed by "canonical#date". A past day's close never changes, so this is
    // cached for hours; it only fronts the DB-miss path that otherwise calls the upstream.
    private val closePriceCache: Cache<String, BigDecimal> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(CLOSE_PRICE_CACHE_TTL_HOURS))
        .maximumSize(CACHE_MAX_SIZE)
        .build()

    override fun latestQuote(symbol: String): Quote? {
        val id = resolveId(symbol, null) ?: return null
        quoteCache.getIfPresent(id.canonical)?.let { return it }
        val stored = quoteRepository.latestByCode(id.canonical)
        if (stored != null && stored.last.signum() != 0 && isQuoteFresh(stored.ts)) {
            return stored.toQuote().also { quoteCache.put(id.canonical, it) }
        }
        val live = fetchAndStoreQuote(id)
        if (live != null) {
            return live
        }
        if (stored != null && stored.last.signum() != 0) {
            return stored.toQuote().also { quoteCache.put(id.canonical, it) }
        }
        return null
    }

    @Transactional
    override fun dailyCandles(symbol: String, limit: Int, type: InstrumentType?): List<Candle> {
        val id = resolveId(symbol, type) ?: return emptyList()
        val cacheKey = "${id.canonical}#$limit"
        dailyCandlesCache.getIfPresent(cacheKey)?.let { return it }
        val stored = candleRepository.recentByCode(id.canonical, limit)
        if (hasUsableSeries(stored, limit)) {
            return stored.map { it.toCandle() }.also { dailyCandlesCache.put(cacheKey, it) }
        }
        return fetchAndStoreDailyCandles(id, limit)
            .also { if (it.isNotEmpty()) dailyCandlesCache.put(cacheKey, it) }
    }

    @Transactional
    override fun dailyChanges(symbol: String, limit: Int, type: InstrumentType?): List<DailyChange> {
        // Reuse the cached daily series so the calendar view shares one cache and fetch path with
        // dailyCandles instead of keeping its own.
        return toDailyChanges(dailyCandles(symbol, limit, type))
    }

    override fun candles(
        symbol: String,
        period: CandlePeriod,
        start: LocalDate?,
        end: LocalDate?,
        type: InstrumentType?,
    ): List<Candle> {
        val id = resolveId(symbol, type) ?: return emptyList()
        if (period == CandlePeriod.DAILY && start == null && end == null) {
            candleSeriesCache.getIfPresent(id.canonical)?.let { return it }
            val stored = candleRepository.recentByCode(id.canonical, DEFAULT_RANGE_LIMIT)
            if (hasUsableSeries(stored, DEFAULT_RANGE_LIMIT)) {
                return stored.map { it.toCandle() }.also { candleSeriesCache.put(id.canonical, it) }
            }
            return fetchAndStoreDailyCandles(id, DEFAULT_RANGE_LIMIT)
                .also { if (it.isNotEmpty()) candleSeriesCache.put(id.canonical, it) }
        }
        if (period == CandlePeriod.DAILY && start != null) {
            val stored = candleRepository.findByCodeAndDateRange(id.canonical, start, end ?: LocalDate.now())
            if (stored.isNotEmpty()) {
                return stored.map { it.toCandle() }
            }
        }
        // Weekly/monthly/intraday, or a daily range with no stored bars: these go straight to the
        // upstream, so a short-lived cache keyed by the full window absorbs repeated identical renders.
        val rangeKey = "${id.canonical}#${period.klt}#$start#$end"
        rangeCandleCache.getIfPresent(rangeKey)?.let { return it }
        for (collector in collectorRegistry.candleCollectors(id.type)) {
            val candles = runCatching {
                collector.fetchCandles(id, period, start, end)
            }.onFailure { cause ->
                logger.debug("Candles fetch skipped for {} at {} via {}: {}", id.canonical, period, collector.sourceName, cause.message)
            }.getOrDefault(emptyList())
            if (candles.isNotEmpty()) {
                return candles.also { rangeCandleCache.put(rangeKey, it) }
            }
        }
        return emptyList()
    }

    override fun closePriceOnDate(symbol: String, date: LocalDate, type: InstrumentType?): BigDecimal? {
        val id = resolveId(symbol, type) ?: return null
        val closeKey = "${id.canonical}#$date"
        closePriceCache.getIfPresent(closeKey)?.let { return it }
        val cached = candleRepository.findByCodeAndDate(id.canonical, date)
        if (cached != null) {
            return cached.close.also { closePriceCache.put(closeKey, it) }
        }
        for (collector in collectorRegistry.candleCollectors(id.type)) {
            val candles = runCatching {
                collector.fetchCandles(id, CandlePeriod.DAILY, date, date)
            }.getOrDefault(emptyList())
            val candle = candles.firstOrNull()
            if (candle != null) {
                persistCandle(id, candle)
                return candle.close.amount.also { closePriceCache.put(closeKey, it) }
            }
        }
        return null
    }

    override fun searchInstruments(keyword: String): List<Instrument> =
        instrumentRepository.searchByKeyword(keyword).map { it.toInstrument() }

    override fun searchInstruments(keyword: String, offset: Int, limit: Int): List<Instrument> =
        instrumentDiscovery.search(keyword, null, offset, limit)

    override fun fetchQuoteOnDemand(symbol: String, type: InstrumentType): Quote? {
        val id = InstrumentId.of(type, bareCodeOf(symbol))
        // Share the hot quote cache with latestQuote so an agent turn hammering the same symbol does
        // not re-hit the upstream every call; the canonical key matches latestQuote's.
        quoteCache.getIfPresent(id.canonical)?.let { return it }
        for (collector in collectorRegistry.quoteCollectors(type)) {
            val quote = runCatching {
                collector.fetchQuote(id)
            }.getOrNull()
            if (quote != null && quote.last.amount.signum() != 0) {
                return quote.also { quoteCache.put(id.canonical, it) }
            }
        }
        return null
    }

    override fun fetchDailyCandlesOnDemand(symbol: String, limit: Int, type: InstrumentType): List<Candle> {
        val id = InstrumentId.of(type, bareCodeOf(symbol))
        val cacheKey = "${id.canonical}#$limit"
        dailyCandlesCache.getIfPresent(cacheKey)?.let { return it }
        for (collector in collectorRegistry.candleCollectors(type)) {
            val candles = runCatching {
                collector.fetchDailyCandles(id, limit)
            }.getOrDefault(emptyList())
            if (candles.isNotEmpty()) {
                return candles.also { dailyCandlesCache.put(cacheKey, it) }
            }
        }
        return emptyList()
    }

    private fun fetchAndStoreQuote(id: InstrumentId): Quote? {
        for (collector in collectorRegistry.quoteCollectors(id.type)) {
            val quote = runCatching {
                collector.fetchQuote(id)
            }.onFailure { cause ->
                logger.debug("Quote fetch skipped for {} via {}: {}", id.canonical, collector.sourceName, cause.message)
            }.getOrNull()
            if (quote != null && quote.last.amount.signum() != 0) {
                logger.info("Quote fetched for {} via {}: last={}", id.canonical, collector.sourceName, quote.last)
                persistQuote(id, quote)
                ensureInstrument(id, quote.name, quote.last.currency)
                quoteCache.put(id.canonical, quote)
                return quote
            }
        }
        logger.warn("Quote unavailable for {}: all sources exhausted", id.canonical)
        return null
    }

    private fun fetchAndStoreDailyCandles(id: InstrumentId, limit: Int): List<Candle> {
        for (collector in collectorRegistry.candleCollectors(id.type)) {
            val candles = runCatching {
                collector.fetchDailyCandles(id, limit)
            }.onFailure { cause ->
                logger.debug("Candles fetch skipped for {} via {}: {}", id.canonical, collector.sourceName, cause.message)
            }.getOrDefault(emptyList())
            if (candles.isNotEmpty()) {
                logger.info("Candles fetched for {} via {}: {} bars", id.canonical, collector.sourceName, candles.size)
                candles.forEach { candle -> persistCandle(id, candle) }
                ensureInstrument(id, null, null)
                invalidateCandleCaches(id.canonical)
                return candles
            }
        }
        logger.warn("Candles unavailable for {}: all sources exhausted", id.canonical)
        return emptyList()
    }

    /**
     * Drops every cached candle view for [canonical] after fresh bars are stored, so the daily series,
     * the per-limit series, and any range views reflect the new data on the next read rather than
     * serving a stale window. (Entry-based caches have no prefix scan, so per-limit/range keys are
     * cleared wholesale; this runs only on a real fetch, which is rare relative to reads.)
     */
    private fun invalidateCandleCaches(canonical: String) {
        candleSeriesCache.invalidate(canonical)
        dailyCandlesCache.invalidateAll()
        rangeCandleCache.invalidateAll()
    }

    /**
     * Persists a minimal instrument row the first time an instrument is priced, so a queried symbol
     * enters the catalog without a separate watchlist add. Existing rows are left untouched here:
     * instrument metadata changes rarely, so it is refreshed on its own cadence rather than on every
     * quote, which keeps a hot quote path from rewriting the same row repeatedly.
     */
    private fun ensureInstrument(id: InstrumentId, name: String?, currency: String?) {
        if (instrumentRepository.findByCode(id.canonical) != null) {
            return
        }
        val instrument = Instrument(
            code = id.code,
            name = name?.ifBlank { id.code } ?: id.code,
            type = id.type,
            currency = currency,
            meta = emptyMap(),
        )
        runCatching { instrumentRepository.save(instrument.toEntity()) }
            .onFailure { cause -> logger.debug("Instrument auto-ingest skipped for {}: {}", id.canonical, cause.message) }
    }

    /**
     * Resolves an input symbol to a typed [InstrumentId] without guessing.
     *
     * Resolution order: an explicit [type] paired with the bare code; then a canonical id parsed
     * from the input ("STOCK_HK.00700"); then the instrument row already stored for a bare code; and
     * finally a discovery lookup that derives the type from the upstream catalog. The discovery step
     * is what lets a never-collected, bare symbol still be priced on demand instead of returning
     * "not found", which was the gap that left uncollected instruments unconquerable.
     */
    private fun resolveId(symbol: String, type: InstrumentType?): InstrumentId? {
        if (type != null) {
            return InstrumentId.of(type, bareCodeOf(symbol))
        }
        val parsed = runCatching { InstrumentId.parse(symbol) }.getOrNull()
        if (parsed != null) {
            return parsed
        }
        val stored = instrumentRepository.findAllInstruments()
            .map { InstrumentId.parse(it.code) }
            .firstOrNull { it.code == symbol }
        if (stored != null) {
            return stored
        }
        return discoverId(symbol)
    }

    /**
     * Derives an [InstrumentId] for a bare [symbol] by searching the upstream catalog, preferring an
     * exact code match so a query like "00700" resolves to STOCK_HK rather than a name match.
     * Returns null when the catalog has no match or the lookup fails, so the caller can report
     * "not found" rather than failing.
     */
    private fun discoverId(symbol: String): InstrumentId? {
        val matches = runCatching {
            instrumentDiscovery.search(symbol, null, DISCOVERY_LIMIT)
        }.onFailure { cause ->
            logger.warn("Discovery lookup failed for {}: {}", symbol, cause.message)
        }.getOrDefault(emptyList())
        val match = matches.firstOrNull { it.code.equals(symbol, ignoreCase = true) }
            ?: matches.firstOrNull()
            ?: return null
        return InstrumentId.of(match.type, match.code)
    }

    /**
     * Returns the bare market code for a symbol that may be a canonical id ("STOCK_HK.00700") or an
     * already-bare code ("00700").
     */
    private fun bareCodeOf(symbol: String): String {
        return runCatching { InstrumentId.parse(symbol).code }.getOrDefault(symbol)
    }

    /**
     * Maps chronologically ordered [candles] to per-day changes against the prior day's close.
     *
     * The first day has no predecessor, so its change is 0.0; this keeps the result length equal to
     * the input rather than dropping the earliest day, which the calendar grid expects.
     */
    private fun toDailyChanges(candles: List<Candle>): List<DailyChange> =
        candles.mapIndexed { index, candle ->
            val prevClose = if (index > 0) candles[index - 1].close.amount.toDouble() else 0.0
            val closeValue = candle.close.amount.toDouble()
            val changePercent = if (prevClose != 0.0) {
                (closeValue - prevClose) / prevClose * 100
            } else {
                0.0
            }
            DailyChange(candle.date, candle.close, changePercent)
        }

    private fun persistCandle(id: InstrumentId, candle: Candle) {
        val resourceId = resourceIdGenerator.nextId(CandleResourceKind)
        candleRepository.saveCandle(candle.toEntity(id.canonical, resourceId))
    }

    private fun persistQuote(id: InstrumentId, quote: Quote) {
        val resourceId = resourceIdGenerator.nextId(QuoteResourceKind)
        quoteRepository.saveQuote(quote.toEntity(id.canonical, resourceId))
    }

    /**
     * Whether the stored bars are a usable recent series rather than a sparse backfill.
     *
     * A single-date lookup ([closePriceOnDate], used when recording a historical buy) persists one
     * isolated bar into the same candle table the series reads from. A plain "is it non-empty" check
     * then treated that one ancient row as the whole series and skipped the real fetch, which is how
     * a chart request returned two bars spanning years instead of the recent window. Requiring both a
     * minimum count and a recent newest bar makes a sparse backfill miss the cache and trigger a full
     * fetch.
     */
    private fun hasUsableSeries(stored: List<*>, limit: Int): Boolean {
        if (stored.isEmpty()) {
            return false
        }
        val newest = (stored.last() as? CandleEntity)?.tradeDate
        if (newest != null && newest.isBefore(LocalDate.now().minusDays(STALE_CANDLE_DAYS))) {
            return false
        }
        // A request for many bars that returns only a handful is a sparse backfill, not the series.
        return stored.size >= minOf(limit, MIN_SERIES_BARS)
    }

    /**
     * Whether a stored quote timestamp is recent enough to serve without refetching. Quotes move
     * intraday, so a stored snapshot older than the TTL is treated as stale.
     */
    private fun isQuoteFresh(timestamp: OffsetDateTime): Boolean =
        timestamp.isAfter(OffsetDateTime.now().minusSeconds(QUOTE_STALE_SECONDS))

    companion object {
        private val logger = LoggerFactory.getLogger(MarketQueryImpl::class.java)
        private const val DEFAULT_RANGE_LIMIT = 365
        private const val DISCOVERY_LIMIT = 10
        private const val QUOTE_CACHE_TTL_SECONDS = 45L
        private const val CANDLE_CACHE_TTL_MINUTES = 10L
        private const val RANGE_CANDLE_CACHE_TTL_MINUTES = 5L
        private const val CLOSE_PRICE_CACHE_TTL_HOURS = 12L
        private const val CACHE_MAX_SIZE = 5_000L
        // A stored quote older than this is refetched; balances freshness against upstream load.
        private const val QUOTE_STALE_SECONDS = 300L
        // The newest stored bar must be within this many days or the series is treated as stale.
        private const val STALE_CANDLE_DAYS = 5L
        // A series shorter than this (for a larger request) is a sparse backfill, not real history.
        private const val MIN_SERIES_BARS = 5
    }
}
