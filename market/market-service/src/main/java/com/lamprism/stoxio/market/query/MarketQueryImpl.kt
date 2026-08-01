package com.lamprism.stoxio.market.query

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.calendar.MarketClosePolicy
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.calendar.TradingCalendar
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandleCoverage
import com.lamprism.stoxio.market.candle.CandleCoverageStatus
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.candle.coverage.CandleCoverageAnalyzer
import com.lamprism.stoxio.market.candle.coverage.DailyCandleObservationScheduleResolver
import com.lamprism.stoxio.market.candle.coverage.DailyCandlePublicationCalendar
import com.lamprism.stoxio.market.candle.persistence.CandleEntity.Companion.toEntity
import com.lamprism.stoxio.market.candle.persistence.CandleRepository
import com.lamprism.stoxio.market.instrument.InstrumentDiscovery
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
import com.lamprism.stoxio.market.instrument.persistence.InstrumentRepository
import com.lamprism.stoxio.market.quote.PriceDataCollectorRegistry
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.market.quote.persistence.QuoteEntity.Companion.toEntity
import com.lamprism.stoxio.market.quote.persistence.QuoteRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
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
    private val priceDataCollectorRegistry: PriceDataCollectorRegistry,
    private val instrumentDiscovery: InstrumentDiscovery,
    private val tradingCalendar: TradingCalendar,
    private val marketClosePolicy: MarketClosePolicy,
    private val candleCoverageAnalyzer: CandleCoverageAnalyzer,
    private val dailyCandlePublicationCalendar: DailyCandlePublicationCalendar,
    private val dailyCandleObservationScheduleResolver: DailyCandleObservationScheduleResolver,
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

    private val rangeCandleCache: Cache<CandleRangeKey, List<Candle>> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(RANGE_CANDLE_CACHE_TTL_MINUTES))
        .maximumWeight(RANGE_CANDLE_CACHE_MAX_CANDLES)
        .weigher { _: CandleRangeKey, candles: List<Candle> -> candles.size.coerceAtLeast(1) }
        .build()

    private val dailyCandleFetches = ConcurrentHashMap<CandleSeriesKey, CompletableFuture<Unit>>()
    private val dailyCandleFetchPermits = Semaphore(MAX_CONCURRENT_DAILY_CANDLE_FETCHES, true)

    override fun resolveInstrument(query: String): InstrumentId {
        return resolveId(query)
            ?: throw StoxioException(MarketErrorCode.ERROR_INSTRUMENT_NOT_FOUND)
    }

    override fun findInstrument(id: InstrumentId): Instrument {
        return instrumentRegistry.find(id)
            ?: throw StoxioException(MarketErrorCode.ERROR_INSTRUMENT_NOT_FOUND)
    }

    override fun searchInstruments(
        keyword: String,
        type: InstrumentType?,
        region: Region?,
        offset: Int,
        limit: Int,
    ): List<Instrument> =
        instrumentDiscovery.search(keyword, type, region, offset, limit)

    override fun quote(id: InstrumentId): Quote {
        return quoteOrNull(id)
            ?: throw StoxioException(MarketErrorCode.ERROR_MARKET_DATA_NOT_FOUND)
    }

    override fun quote(id: InstrumentId, date: LocalDate): Quote {
        if (!tradingCalendar.isTradingDay(id.region, date)) {
            throw StoxioException(MarketErrorCode.ERROR_NON_TRADING_DAY)
        }
        val target = candleOnDateOrNull(id, date, CandleAdjustmentBasis.FORWARD_ADJUSTED)
            ?: throw StoxioException(MarketErrorCode.ERROR_MARKET_DATA_NOT_FOUND)
        val previous = previousCandleOrNull(id, date, CandleAdjustmentBasis.FORWARD_ADJUSTED)
        return quoteFromCandle(id, target, previous)
    }

    override fun quotes(ids: List<InstrumentId>): Map<String, Quote> {
        val uniqueIds = ids.distinctBy { it.canonical }
        return quotesOrPartial(uniqueIds)
    }

    override fun quotes(ids: List<InstrumentId>, date: LocalDate): Map<String, Quote> {
        val result = linkedMapOf<String, Quote>()
        for (id in ids.distinctBy { it.canonical }) {
            result[id.canonical] = quote(id, date)
        }
        return result
    }

    // Non-transactional: a window with no stored bars falls back to blocking upstream fetches, so an
    // outer transaction would pin a connection across the network call. Per-bar persists are isolated
    // by the repository and the post-fetch read is a fresh auto-commit query.
    override fun candles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        if (startDate.isAfter(endDate)) {
            throw StoxioException(MarketErrorCode.ERROR_INVALID_DATE_RANGE)
        }
        val rangeKey = CandleRangeKey(id.canonical, period, startDate, endDate, adjustmentBasis)
        rangeCandleCache.getIfPresent(rangeKey)?.let { return it }
        if (period == CandlePeriod.DAILY) {
            return completeDailyCandles(id, rangeKey)
        }
        val stored = storedCandles(id, period, startDate, endDate, adjustmentBasis)
        if (stored.isNotEmpty()) {
            rangeCandleCache.put(rangeKey, stored)
            return stored
        }
        val fetched = fetchAndStoreCandles(id, period, startDate, endDate, adjustmentBasis)
        if (fetched.isEmpty()) {
            return emptyList()
        }
        val persisted = storedCandles(id, period, startDate, endDate, adjustmentBasis)
        val result = persisted.ifEmpty { fetched }
        rangeCandleCache.put(rangeKey, result)
        return result
    }

    override fun dailyCandleCoverage(
        id: InstrumentId,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): CandleCoverage {
        if (startDate.isAfter(endDate)) {
            throw StoxioException(MarketErrorCode.ERROR_INVALID_DATE_RANGE)
        }
        val stored = storedCandles(id, CandlePeriod.DAILY, startDate, endDate, adjustmentBasis)
        return analyzeDailyCoverage(id, startDate, endDate, adjustmentBasis, stored)
    }

    private fun completeDailyCandles(
        id: InstrumentId,
        rangeKey: CandleRangeKey,
    ): List<Candle> {
        val seriesKey = CandleSeriesKey(id.canonical, CandlePeriod.DAILY, rangeKey.adjustmentBasis)
        var attemptedFetch = false
        while (true) {
            val stored = storedCandles(
                id,
                CandlePeriod.DAILY,
                rangeKey.startDate,
                rangeKey.endDate,
                rangeKey.adjustmentBasis,
            )
            val coverage = analyzeDailyCoverage(
                id,
                rangeKey.startDate,
                rangeKey.endDate,
                rangeKey.adjustmentBasis,
                stored,
            )
            if (coverage.status == CandleCoverageStatus.COMPLETE) {
                rangeCandleCache.put(rangeKey, stored)
                return stored
            }
            if (attemptedFetch) {
                return stored
            }

            val leader = CompletableFuture<Unit>()
            val activeFetch = dailyCandleFetches.putIfAbsent(seriesKey, leader)
            if (activeFetch != null) {
                awaitDailyCandleFetch(activeFetch)
                continue
            }
            try {
                acquireDailyCandleFetchPermit()
                try {
                    fetchDailyCandleGaps(id, rangeKey, coverage)
                    attemptedFetch = true
                } finally {
                    dailyCandleFetchPermits.release()
                }
                leader.complete(Unit)
            } catch (cause: Throwable) {
                leader.completeExceptionally(cause)
                throw cause
            } finally {
                dailyCandleFetches.remove(seriesKey, leader)
            }
        }
    }

    private fun acquireDailyCandleFetchPermit() {
        if (!dailyCandleFetchPermits.tryAcquire()) {
            throw StoxioException(MarketErrorCode.ERROR_MARKET_DATA_NOT_FOUND)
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

    private fun fetchDailyCandleGaps(
        id: InstrumentId,
        rangeKey: CandleRangeKey,
        coverage: CandleCoverage,
    ) {
        for (gap in coverage.gaps) {
            val fetched = fetchAndStoreCandlesResult(
                id,
                CandlePeriod.DAILY,
                gap.startDate,
                gap.endDate,
                rangeKey.adjustmentBasis,
            )
            if (!fetched.responded) {
                continue
            }
            instrumentRepository.recordObservationRange(
                id = id,
                adjustmentBasis = rangeKey.adjustmentBasis,
                verifiedFromDate = gap.startDate,
                verifiedThroughDate = gap.endDate,
                observedDates = fetched.candles.map { candle -> candle.date },
                source = fetched.sourceName.orEmpty(),
            )
        }
    }

    private fun analyzeDailyCoverage(
        id: InstrumentId,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
        stored: List<Candle>,
    ): CandleCoverage {
        val latestExpectedDate = dailyCandlePublicationCalendar.latestExpectedDate(id, clock)
        val storedDates = stored.mapTo(mutableSetOf()) { candle -> candle.date }
        val schedule = dailyCandleObservationScheduleResolver.resolve(
            id = id,
            adjustmentBasis = adjustmentBasis,
            startDate = startDate,
            endDate = endDate,
            latestExpectedDate = latestExpectedDate,
            storedDates = storedDates,
        )
        return candleCoverageAnalyzer.analyze(
            startDate = startDate,
            endDate = endDate,
            expectedDates = schedule.expectedDates,
            storedDates = storedDates,
            exclusions = schedule.exclusions,
        )
    }

    private fun quoteOrNull(id: InstrumentId): Quote? {
        quoteCache.getIfPresent(id.canonical)?.let { return it }
        val stored = quoteRepository.latestByCode(id)
        if (stored != null && stored.last.signum() != 0 &&
            (isQuoteFresh(stored.ts) || marketClosePolicy.canReuseSnapshot(id, stored.tradeDate))
        ) {
            return canonicalQuote(id, stored.toQuote()).also { quoteCache.put(id.canonical, it) }
        }
        val live = fetchAndStoreQuote(id)
        if (live != null) {
            return live
        }
        if (stored != null && stored.last.signum() != 0) {
            return canonicalQuote(id, stored.toQuote()).also { quoteCache.put(id.canonical, it) }
        }
        return null
    }

    private fun quotesOrPartial(ids: List<InstrumentId>): Map<String, Quote> {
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
            if (stored != null && stored.last.signum() != 0 &&
                (isQuoteFresh(stored.ts) || marketClosePolicy.canReuseSnapshot(id, stored.tradeDate))
            ) {
                val quote = canonicalQuote(id, stored.toQuote())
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
                val quote = canonicalQuote(id, stored.toQuote())
                quoteCache.put(id.canonical, quote)
                result[id.canonical] = quote
            }
        }
        return result
    }

    private fun storedCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        val stored = if (period == CandlePeriod.DAILY) {
            candleRepository.findByCodeAndDateRange(id, startDate, endDate, adjustmentBasis)
        } else {
            candleRepository.findByCodeAndPeriodRange(id, period, startDate, endDate, adjustmentBasis)
        }
        return stored.map { it.toCandle() }
    }

    private fun fetchAndStoreCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> = fetchAndStoreCandlesResult(
        id,
        period,
        startDate,
        endDate,
        adjustmentBasis,
    ).candles

    private fun fetchAndStoreCandlesResult(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): CandleFetchResult {
        val sources = priceDataCollectorRegistry.candleCollectors(id, period, adjustmentBasis)
        var respondingSource: String? = null
        for (collector in sources) {
            val response = runCatching {
                collector.fetchCandles(id, period, startDate, endDate, adjustmentBasis)
            }.onFailure { cause ->
                logger.info(
                    "Candles source {} skipped for {} at {}: {}",
                    collector.sourceName, id.canonical, period, cause.message
                )
            }.getOrNull() ?: continue
            respondingSource = collector.sourceName
            val normalized = response
                .map { candle -> withPeriod(candle, period) }
                .filter { candle -> !candle.date.isBefore(startDate) && !candle.date.isAfter(endDate) }
            if (normalized.isNotEmpty()) {
                logger.info(
                    "Candles fetched for {} at {} via {}: {} bars",
                    id.canonical, period, collector.sourceName, normalized.size
                )
                candleRepository.saveCandles(
                    normalized.map { candle -> candle.toEntity(id, adjustmentBasis) },
                )
                invalidateCandleCaches(id, period, startDate, endDate, adjustmentBasis)
                instrumentRegistry.recordObserved(id, null)
                return CandleFetchResult(normalized, true, collector.sourceName)
            }
        }
        val tried = sources.joinToString(", ") { it.sourceName }
        logger.warn(
            "Candles unavailable for {} at {} with adjustment basis {}: sources [{}] exhausted",
            id.canonical,
            period,
            adjustmentBasis,
            tried,
        )
        return CandleFetchResult(emptyList(), respondingSource != null, respondingSource)
    }

    private data class CandleFetchResult(
        val candles: List<Candle>,
        val responded: Boolean,
        val sourceName: String?,
    )

    private fun candleOnDateOrNull(
        id: InstrumentId,
        date: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): Candle? {
        return candles(id, CandlePeriod.DAILY, date, date, adjustmentBasis)
            .firstOrNull { it.date == date }
    }

    private fun previousCandleOrNull(
        id: InstrumentId,
        date: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): Candle? {
        val startDate = date.minusDays(BASELINE_LOOKBACK_DAYS)
        val endDate = date.minusDays(1)
        return candles(id, CandlePeriod.DAILY, startDate, endDate, adjustmentBasis)
            .lastOrNull { it.date.isBefore(date) }
    }

    private fun quoteFromCandle(id: InstrumentId, target: Candle, previous: Candle?): Quote {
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

    private fun fetchAndStoreQuote(id: InstrumentId): Quote? {
        val sources = priceDataCollectorRegistry.quoteCollectors(id)
        for (collector in sources) {
            val result = runCatching {
                collector.fetchQuote(id)
            }.onFailure { cause ->
                logger.info(
                    "Quote source {} skipped for {}: {}",
                    collector.sourceName, id.canonical, cause.message
                )
            }.getOrNull()
            val quote = result?.let { value -> canonicalQuote(id, value) }
            if (quote != null && quote.last.amount.signum() != 0) {
                logger.info(
                    "Quote fetched for {} via {}: last={}",
                    id.canonical, collector.sourceName, quote.last
                )
                persistQuote(id, quote)
                instrumentRegistry.recordObserved(id, null)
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
            .flatMap { priceDataCollectorRegistry.quoteCollectors(it) }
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
                val quote = fetched[id.canonical]?.let { value -> canonicalQuote(id, value) } ?: continue
                if (quote.last.amount.signum() == 0) {
                    continue
                }
                persistQuote(id, quote)
                instrumentRegistry.recordObserved(id, null)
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

    private fun canonicalQuote(id: InstrumentId, quote: Quote): Quote {
        if (quote.instrumentId == id.canonical) {
            return quote
        }
        return quote.copy(instrumentId = id.canonical)
    }

    /**
     * Drops cached range views after fresh bars are stored, so later reads reflect the database.
     */
    private fun invalidateCandleCaches(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ) {
        rangeCandleCache.asMap().keys.removeIf { key ->
            key.instrumentId == id.canonical &&
                key.period == period &&
                key.adjustmentBasis == adjustmentBasis &&
                !key.endDate.isBefore(startDate) &&
                !key.startDate.isAfter(endDate)
        }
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
        val stored = instrumentRepository.findStoredByBareCode(symbol)?.code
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
        val id = InstrumentId.of(match.type, match.region, match.code)
        instrumentRegistry.recordObserved(id, match.name)
        return id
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
     * Whether a stored quote timestamp is recent enough to serve without refetching. Quotes move
     * intraday, so a stored snapshot older than the TTL is treated as stale.
     */
    private fun isQuoteFresh(timestamp: Instant): Boolean =
        timestamp.isAfter(clock.instant().minusSeconds(QUOTE_STALE_SECONDS))

    private data class CandleRangeKey(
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
        private val logger = logger<MarketQueryImpl>()
        private const val DISCOVERY_LIMIT = 10
        private const val QUOTE_CACHE_TTL_SECONDS = 45L
        private const val RANGE_CANDLE_CACHE_TTL_MINUTES = 5L
        private const val CACHE_MAX_SIZE = 5_000L
        private const val RANGE_CANDLE_CACHE_MAX_CANDLES = 100_000L
        private const val MAX_CONCURRENT_DAILY_CANDLE_FETCHES = 2
        private const val DAILY_CANDLE_FETCH_WAIT_SECONDS = 30L

        // A stored quote older than this is refetched; balances freshness against upstream load.
        private const val QUOTE_STALE_SECONDS = 300L

        // Days read before a range's start so the first in-range day has a predecessor to diff
        // against; spans weekends and long holidays to reach the prior trading day.
        private const val BASELINE_LOOKBACK_DAYS = 14L
    }
}
