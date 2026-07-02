package com.lamprism.stoxio.market.query

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandleAdjustmentBasis
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.DailyChange
import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentDiscovery
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentRegistry
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.Quote
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.collector.CollectorRegistry
import com.lamprism.stoxio.market.persistence.CandleEntity
import com.lamprism.stoxio.market.persistence.CandleEntity.Companion.toEntity
import com.lamprism.stoxio.market.persistence.CandleRepository
import com.lamprism.stoxio.market.persistence.InstrumentRepository
import com.lamprism.stoxio.market.persistence.QuoteEntity.Companion.toEntity
import com.lamprism.stoxio.market.persistence.QuoteRepository
import java.math.BigDecimal
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.slf4j.logger
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service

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
    private val instrumentRegistry: InstrumentRegistry,
    private val collectorRegistry: CollectorRegistry,
    private val instrumentDiscovery: InstrumentDiscovery,
    private val clock: Clock,
) : MarketQuery {

    /**
     * Short-lived read caches in front of the database, keyed by canonical id. They absorb the
     * bursty repeated reads an agent turn or a dashboard render produces without hitting Postgres
     * every time; the database stays the durable layer and these only front reads. Keys are based on
     * id.canonical, so every InstrumentType (STOCK/CURRENCY/FUND/INDEX/ETF/BOND/FUTURES) is covered by
     * the same caches without per-type branching.
     */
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

    // Period/range candle queries keyed by "canonical#klt#start#end". Storage is still the durable
    // layer; this absorbs repeated chart renders of the same window.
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

    override fun resolveInstrument(query: String): InstrumentId? = resolveId(query)

    override fun latestQuote(id: InstrumentId): Quote? {
        quoteCache.getIfPresent(id.canonical)?.let { return it }
        val stored = quoteRepository.latestByCode(id)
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

    override fun quoteOnDate(id: InstrumentId, date: LocalDate): Quote? {
        val start = date.minusDays(BASELINE_LOOKBACK_DAYS)
        val candles = candles(id, CandlePeriod.DAILY, start, date)
        val target = candles.lastOrNull { !it.date.isAfter(date) } ?: return null
        val previous = candles.lastOrNull { it.date.isBefore(target.date) }
        val changePercent = if (previous != null && previous.close.amount.signum() != 0) {
            val current = target.close.amount.toDouble()
            val baseline = previous.close.amount.toDouble()
            (current - baseline) / baseline * 100
        } else {
            0.0
        }
        return Quote(
            instrumentId = id.canonical,
            last = target.close,
            changePercent = changePercent,
            timestamp = target.barAt.toInstant(),
            open = target.open,
            high = target.high,
            low = target.low,
            volume = target.volume,
        )
    }

    override fun latestQuotes(ids: List<InstrumentId>): Map<String, Quote> {
        if (ids.isEmpty()) {
            return emptyMap()
        }
        val result = linkedMapOf<String, Quote>()
        val unresolved = mutableListOf<InstrumentId>()
        for (id in ids.distinctBy { it.canonical }) {
            val cached = quoteCache.getIfPresent(id.canonical)
            if (cached != null) {
                result[id.canonical] = cached
                continue
            }
            val stored = quoteRepository.latestByCode(id)
            if (stored != null && stored.last.signum() != 0 && isQuoteFresh(stored.ts)) {
                val quote = stored.toQuote()
                quoteCache.put(id.canonical, quote)
                result[id.canonical] = quote
                continue
            }
            unresolved.add(id)
        }
        if (unresolved.isEmpty()) {
            return result
        }
        val fetched = fetchAndStoreQuotes(unresolved)
        result.putAll(fetched)
        val remaining = unresolved.filter { fetched[it.canonical] == null }
        for (id in remaining) {
            val stored = quoteRepository.latestByCode(id)
            if (stored != null && stored.last.signum() != 0) {
                val quote = stored.toQuote()
                quoteCache.put(id.canonical, quote)
                result[id.canonical] = quote
            }
        }
        return result
    }

    @Deprecated(message = "replace with findInstrument")
    override fun instrumentName(id: InstrumentId): String? {
        return instrumentRegistry.find(id)?.name ?: id.code
    }

    override fun findInstrument(id: InstrumentId): Instrument? {
        return instrumentRegistry.find(id)
    }

    // Deliberately NOT @Transactional: a DB miss falls back to a blocking upstream fetch
    // (fetchAndStoreDailyCandles), so a surrounding transaction would pin a JDBC connection for the
    // whole network round-trip and exhaust the pool under load. Writes commit on their own
    // (REQUIRES_NEW in the repositories) and the reads are single queries, so no outer transaction is
    // needed. Mirrors candles() and MarketCollectScheduler.
    override fun dailyCandles(
        id: InstrumentId,
        limit: Int,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        val cacheKey = "${id.canonical}#$limit#$adjustmentBasis"
        dailyCandlesCache.getIfPresent(cacheKey)?.let { return it }
        val stored = candleRepository.recentByCode(id, limit, adjustmentBasis)
        if (hasUsableSeries(id, stored, limit)) {
            return stored.map { it.toCandle() }.also { dailyCandlesCache.put(cacheKey, it) }
        }
        return fetchAndStoreDailyCandles(id, limit, adjustmentBasis)
            .also { if (it.isNotEmpty()) dailyCandlesCache.put(cacheKey, it) }
    }

    override fun dailyChanges(id: InstrumentId, limit: Int): List<DailyChange> {
        // Non-transactional for the same reason as dailyCandles, which it delegates to.
        // Reuse the cached daily series so the calendar view shares one cache and fetch path with
        // dailyCandles instead of keeping its own.
        return toDailyChanges(dailyCandles(id, limit, CandleAdjustmentBasis.FORWARD_ADJUSTED))
    }

    // Non-transactional: a window with no stored bars falls back to a blocking upstream fetch, so an
    // outer transaction would pin a connection across the network call. The per-bar persists are
    // REQUIRES_NEW and the post-fetch re-read is a fresh auto-commit query that still sees the just-
    // committed rows under READ_COMMITTED.
    override fun dailyChanges(
        id: InstrumentId,
        start: LocalDate,
        end: LocalDate,
    ): List<DailyChange> {
        // Read from before `start` so the first in-range day has a predecessor to diff against; the
        // baseline rows are trimmed from the result below. A fortnight reliably spans weekends and
        // long holidays to reach the prior trading day.
        val fetchStart = start.minusDays(BASELINE_LOOKBACK_DAYS)
        var stored = candleRepository.findByCodeAndDateRange(id, fetchStart, end)
        var fetchedCandles = emptyList<Candle>()
        // Collect + persist only when the window itself has no stored bars. Bars before `start` are
        // baseline-only and do not by themselves count as the window being present.
        if (stored.none { !it.barAt.toLocalDate().isBefore(start) }) {
            val sources = collectorRegistry.candleCollectors(id)
            for (collector in sources) {
                val fetched = runCatching {
                    collector.fetchCandles(id, CandlePeriod.DAILY, fetchStart, end)
                }.onFailure { cause ->
                    logger.info(
                        "Range candles source {} failed for {}: {}",
                        collector.sourceName, id.canonical, cause.message
                    )
                }.getOrDefault(emptyList())
                if (fetched.isNotEmpty()) {
                    logger.info(
                        "Range candles fetched for {} via {}: {} bars [{}..{}]",
                        id.canonical,
                        collector.sourceName,
                        fetched.size,
                        fetchStart,
                        end
                    )
                    // Upstream only returns real trading-day bars, so persisting each satisfies
                    // "no zero placeholder for non-trading days" with no extra filtering.
                    fetched.forEach { candle -> persistCandle(id, candle, CandleAdjustmentBasis.FORWARD_ADJUSTED) }
                    fetchedCandles = fetched
                    instrumentRegistry.recordObserved(id, null)
                    invalidateCandleCaches(id.canonical)
                    break
                }
            }
            // Re-read so the database is the single source of truth (dedups against any pre-existing
            // bars and yields a clean chronological series).
            stored = candleRepository.findByCodeAndDateRange(id, fetchStart, end)
        }
        val candles = stored.map { it.toCandle() }.ifEmpty {
            fetchedCandles
        }
        val changes = toDailyChanges(candles)
        // Drop the baseline days that sit before the requested window.
        return changes.filter { !it.date.isBefore(start) }
    }

    override fun candles(
        id: InstrumentId,
        period: CandlePeriod,
        start: LocalDate?,
        end: LocalDate?,
    ): List<Candle> {
        if (period == CandlePeriod.DAILY && start == null && end == null) {
            candleSeriesCache.getIfPresent(id.canonical)?.let { return it }
            val stored = candleRepository.recentByCode(id, DEFAULT_RANGE_LIMIT)
            if (hasUsableSeries(id, stored, DEFAULT_RANGE_LIMIT)) {
                return stored.map { it.toCandle() }.also { candleSeriesCache.put(id.canonical, it) }
            }
            return fetchAndStoreDailyCandles(id, DEFAULT_RANGE_LIMIT, CandleAdjustmentBasis.FORWARD_ADJUSTED)
                .also { if (it.isNotEmpty()) candleSeriesCache.put(id.canonical, it) }
        }
        val effectiveEnd = end ?: todayFor(id)
        val effectiveStart = start ?: effectiveEnd.minusDays(DEFAULT_RANGE_DAYS)
        if (period == CandlePeriod.DAILY && (start != null || end != null)) {
            val stored = candleRepository.findByCodeAndDateRange(id, effectiveStart, effectiveEnd)
            if (stored.isNotEmpty()) {
                return stored.map { it.toCandle() }
            }
        }
        if (period != CandlePeriod.DAILY) {
            val stored = candleRepository.findByCodeAndPeriodRange(id, period, effectiveStart, effectiveEnd)
            if (stored.isNotEmpty()) {
                return stored.map { it.toCandle() }
            }
        }
        // A short-lived cache keyed by the full window absorbs repeated identical renders while the
        // persistent store fills on misses.
        val rangeKey = "${id.canonical}#${period.klt}#$start#$end"
        rangeCandleCache.getIfPresent(rangeKey)?.let { return it }
        val sources = collectorRegistry.candleCollectors(id)
        for (collector in sources) {
            val candles = runCatching {
                collector.fetchCandles(id, period, effectiveStart, effectiveEnd)
            }.onFailure { cause ->
                logger.info(
                    "Candles source {} skipped for {} at {}: {}",
                    collector.sourceName, id.canonical, period, cause.message
                )
            }.getOrDefault(emptyList())
            if (candles.isNotEmpty()) {
                logger.info(
                    "Candles fetched for {} at {} via {}: {} bars",
                    id.canonical, period, collector.sourceName, candles.size
                )
                val normalized = candles.map { candle -> withPeriod(candle, period) }
                normalized.forEach { candle -> persistCandle(id, candle, CandleAdjustmentBasis.FORWARD_ADJUSTED) }
                invalidateCandleCaches(id.canonical)
                instrumentRegistry.recordObserved(id, null)
                return normalized.also { rangeCandleCache.put(rangeKey, it) }
            }
        }
        val tried = sources.joinToString(", ") { it.sourceName }
        logger.warn("Candles unavailable for {} at {}: sources [{}] exhausted", id.canonical, period, tried)
        return emptyList()
    }

    override fun closePriceOnDate(
        id: InstrumentId,
        date: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): BigDecimal? {
        val closeKey = "${id.canonical}#$date#$adjustmentBasis"
        closePriceCache.getIfPresent(closeKey)?.let { return it }
        val cached = candleRepository.findByCodeAndDate(id, date, adjustmentBasis)
        if (cached != null) {
            return cached.close.also { closePriceCache.put(closeKey, it) }
        }
        val sources = collectorRegistry.candleCollectors(id, adjustmentBasis)
        for (collector in sources) {
            val candles = runCatching {
                collector.fetchCandles(id, CandlePeriod.DAILY, date, date, adjustmentBasis)
            }.onFailure { cause ->
                logger.info(
                    "Close price source {} skipped for {} on {}: {}",
                    collector.sourceName, id.canonical, date, cause.message
                )
            }.getOrDefault(emptyList())
            val candle = candles.firstOrNull()
            if (candle != null) {
                logger.info(
                    "Close price fetched for {} on {} via {}: {}",
                    id.canonical, date, collector.sourceName, candle.close
                )
                persistCandle(id, candle, adjustmentBasis)
                return candle.close.amount.also { closePriceCache.put(closeKey, it) }
            }
        }
        val tried = sources.joinToString(", ") { it.sourceName }
        logger.warn("Close price unavailable for {} on {}: sources [{}] exhausted", id.canonical, date, tried)
        return null
    }

    override fun searchInstruments(keyword: String): List<Instrument> =
        instrumentRepository.searchByKeyword(keyword).map { it.toInstrument() }

    override fun searchInstruments(keyword: String, offset: Int, limit: Int): List<Instrument> =
        searchInstruments(keyword, null, null, offset, limit)

    override fun searchInstruments(
        keyword: String,
        type: InstrumentType?,
        region: Region?,
        offset: Int,
        limit: Int,
    ): List<Instrument> =
        instrumentDiscovery.search(keyword, type, region, offset, limit)

    override fun fetchQuoteOnDemand(id: InstrumentId): Quote? {
        // Share the hot quote cache with latestQuote so an agent turn hammering the same symbol does
        // not re-hit the upstream every call; the canonical key matches latestQuote's.
        quoteCache.getIfPresent(id.canonical)?.let { return it }
        val sources = collectorRegistry.quoteCollectors(id)
        for (collector in sources) {
            val quote = runCatching {
                collector.fetchQuote(id).quote
            }.onFailure { cause ->
                logger.info(
                    "Quote source {} skipped for {}: {}",
                    collector.sourceName, id.canonical, cause.message
                )
            }.getOrNull()
            if (quote != null && quote.last.amount.signum() != 0) {
                logger.info(
                    "Quote fetched on-demand for {} via {}: last={}",
                    id.canonical, collector.sourceName, quote.last
                )
                return quote.also { quoteCache.put(id.canonical, it) }
            }
        }
        val tried = sources.joinToString(", ") { it.sourceName }
        logger.warn("Quote unavailable for {}: all sources [{}] exhausted", id.canonical, tried)
        return null
    }

    override fun fetchDailyCandlesOnDemand(id: InstrumentId, limit: Int): List<Candle> {
        val cacheKey = "${id.canonical}#$limit#${CandleAdjustmentBasis.FORWARD_ADJUSTED}"
        dailyCandlesCache.getIfPresent(cacheKey)?.let { return it }
        val sources = collectorRegistry.candleCollectors(id)
        for (collector in sources) {
            val candles = runCatching {
                collector.fetchDailyCandles(id, limit)
            }.onFailure { cause ->
                logger.info(
                    "Candles source {} skipped for {}: {}",
                    collector.sourceName, id.canonical, cause.message
                )
            }.getOrDefault(emptyList())
            if (candles.isNotEmpty()) {
                logger.info(
                    "Candles fetched on-demand for {} via {}: {} bars",
                    id.canonical, collector.sourceName, candles.size
                )
                return candles.also { dailyCandlesCache.put(cacheKey, it) }
            }
        }
        val tried = sources.joinToString(", ") { it.sourceName }
        logger.warn("Candles unavailable for {}: all sources [{}] exhausted", id.canonical, tried)
        return emptyList()
    }

    private fun fetchAndStoreQuote(id: InstrumentId): Quote? {
        val sources = collectorRegistry.quoteCollectors(id)
        for (collector in sources) {
            val result = runCatching {
                collector.fetchQuote(id)
            }.onFailure { cause ->
                logger.info(
                    "Quote source {} skipped for {}: {}",
                    collector.sourceName, id.canonical, cause.message
                )
            }.getOrNull()
            val quote = result?.quote
            if (quote != null && quote.last.amount.signum() != 0) {
                logger.info(
                    "Quote fetched for {} via {}: last={}",
                    id.canonical, collector.sourceName, quote.last
                )
                persistQuote(id, quote)
                instrumentRegistry.recordObserved(id, result.name)
                quoteCache.put(id.canonical, quote)
                return quote
            }
            if (result != null) {
                logger.info(
                    "Quote source {} returned zero-price for {}",
                    collector.sourceName, id.canonical
                )
            }
        }
        val tried = sources.joinToString(", ") { it.sourceName }
        logger.warn("Quote unavailable for {}: all sources [{}] exhausted", id.canonical, tried)
        return null
    }

    private fun fetchAndStoreQuotes(ids: List<InstrumentId>): Map<String, Quote> {
        if (ids.isEmpty()) {
            return emptyMap()
        }
        val result = linkedMapOf<String, Quote>()
        val remaining = ids.distinctBy { it.canonical }.toMutableList()
        val collectors = remaining
            .flatMap { collectorRegistry.quoteCollectors(it) }
            .distinctBy { it.sourceName }
        for (collector in collectors) {
            val supported = remaining.filter { collector.supportsQuote(it) }
            if (supported.isEmpty()) {
                continue
            }
            val fetched = runCatching {
                collector.fetchQuotes(supported)
            }.onFailure { cause ->
                logger.info(
                    "Quote source {} skipped for {} instruments: {}",
                    collector.sourceName, supported.size, cause.message
                )
            }.getOrDefault(emptyMap())
            if (fetched.isEmpty()) {
                continue
            }
            for (id in supported) {
                val collected = fetched[id.canonical] ?: continue
                val quote = collected.quote
                if (quote.last.amount.signum() == 0) {
                    continue
                }
                persistQuote(id, quote)
                instrumentRegistry.recordObserved(id, collected.name)
                quoteCache.put(id.canonical, quote)
                result[id.canonical] = quote
            }
            remaining.removeIf { result[it.canonical] != null }
            if (remaining.isEmpty()) {
                break
            }
        }
        if (remaining.isNotEmpty()) {
            val missing = remaining.joinToString(", ") { it.canonical }
            logger.warn("Quotes unavailable for instruments: {}", missing)
        }
        return result
    }

    private fun fetchAndStoreDailyCandles(
        id: InstrumentId,
        limit: Int,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        val sources = collectorRegistry.candleCollectors(id, adjustmentBasis)
        for (collector in sources) {
            val candles = runCatching {
                collector.fetchDailyCandles(id, limit, adjustmentBasis)
            }.onFailure { cause ->
                logger.info(
                    "Candles source {} skipped for {}: {}",
                    collector.sourceName, id.canonical, cause.message
                )
            }.getOrDefault(emptyList())
            if (candles.isNotEmpty()) {
                logger.info(
                    "Candles fetched for {} via {}: {} bars",
                    id.canonical, collector.sourceName, candles.size
                )
                candles.forEach { candle -> persistCandle(id, candle, adjustmentBasis) }
                instrumentRegistry.recordObserved(id, null)
                invalidateCandleCaches(id.canonical)
                return candles
            }
        }
        val tried = sources.joinToString(", ") { it.sourceName }
        logger.warn("Candles unavailable for {}: all sources [{}] exhausted", id.canonical, tried)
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
     * Resolves an input string to a typed [InstrumentId] without guessing.
     *
     * Resolution order: a canonical id parsed from the input ("STOCK.HK.00700", which carries type and
     * region); then the instrument row already stored for a bare code; and finally a discovery lookup
     * that derives the type and region from the upstream catalog. The discovery step is what lets a
     * never-collected, bare symbol still be priced on demand instead of returning "not found".
     */
    private fun resolveId(symbol: String): InstrumentId? {
        val parsed = runCatching { InstrumentId.parse(symbol) }.getOrNull()
        if (parsed != null) {
            return parsed
        }
        val stored = instrumentRepository.findAllInstruments()
            .map { it.code }
            .firstOrNull { it.code == symbol }
        if (stored != null) {
            return stored
        }
        return discoverId(symbol)
    }

    /**
     * Derives an [InstrumentId] for a bare [symbol] by searching the upstream catalog, preferring an
     * exact code match so a query like "00700" resolves to STOCK.HK rather than a name match.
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
        return InstrumentId.of(match.type, match.region, match.code)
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

    private fun persistCandle(
        id: InstrumentId,
        candle: Candle,
        adjustmentBasis: CandleAdjustmentBasis,
    ) {
        // saveCandle runs in its own (REQUIRES_NEW) transaction and lets a lost insert race surface as
        // a DataIntegrityViolationException after cleanly rolling back that inner transaction. Catch it
        // here, in the outer transaction: the bar the race wanted now exists, so a duplicate is a no-op.
        runCatching { candleRepository.saveCandle(candle.toEntity(id, adjustmentBasis)) }
            .onFailure { cause ->
                if (cause !is DataIntegrityViolationException) {
                    throw cause
                }
                logger.debug("Candle insert race for {} on {}: already stored", id.canonical, candle.date)
            }
    }

    private fun withPeriod(candle: Candle, period: CandlePeriod): Candle {
        if (candle.period == period) {
            return candle
        }
        return candle.copy(period = period)
    }

    private fun persistQuote(id: InstrumentId, quote: Quote) {
        val tradeDate = MarketRegion.tradeDateOf(id.region, quote.timestamp)
        // Same race handling as persistCandle: a lost insert race rolls back the inner transaction and
        // surfaces here, where the winner's row is then updated with this snapshot.
        runCatching { quoteRepository.saveQuote(quote.toEntity(id, tradeDate)) }
            .onFailure { cause ->
                if (cause !is DataIntegrityViolationException) {
                    throw cause
                }
                logger.debug("Quote insert race for {} on {}: retrying as update", id.canonical, tradeDate)
                quoteRepository.updateExisting(quote.toEntity(id, tradeDate))
            }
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
    private fun hasUsableSeries(id: InstrumentId, stored: List<*>, limit: Int): Boolean {
        if (stored.isEmpty()) {
            return false
        }
        val newest = (stored.last() as? CandleEntity)?.barAt?.toLocalDate()
        if (newest != null && newest.isBefore(todayFor(id).minusDays(STALE_CANDLE_DAYS))) {
            return false
        }
        // A request for many bars that returns only a handful is a sparse backfill, not the series.
        return stored.size >= minOf(limit, MIN_SERIES_BARS)
    }

    private fun todayFor(id: InstrumentId): LocalDate =
        MarketRegion.tradeDateOf(id.region, clock.instant())

    /**
     * Whether a stored quote timestamp is recent enough to serve without refetching. Quotes move
     * intraday, so a stored snapshot older than the TTL is treated as stale.
     */
    private fun isQuoteFresh(timestamp: Instant): Boolean =
        timestamp.isAfter(Instant.now().minusSeconds(QUOTE_STALE_SECONDS))

    companion object {
        private val logger = logger<MarketQueryImpl>()
        private const val DEFAULT_RANGE_LIMIT = 365
        private const val DEFAULT_RANGE_DAYS = 365L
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

        // Days read before a range's start so the first in-range day has a predecessor to diff
        // against; spans weekends and long holidays to reach the prior trading day. Trimmed off
        // before returning. Mirrors MarketDataCollector.CALENDAR_DAYS_BUFFER.
        private const val BASELINE_LOOKBACK_DAYS = 14L
    }
}
