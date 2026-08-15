package com.lamprism.stoxio.market.upstream.eastmoney.fund

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.time.Duration
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * The authoritative catalog of open-ended funds, sourced from EastMoney's full fund list
 * (fundcode_search.js). The list is a single JavaScript array literal
 * `var r=[["000001","HXCZHH","华夏成长混合","混合型-灵活","..."],...]`, one row per fund.
 *
 * It exists because the search-suggest API cannot be trusted to tag every fund: an open-ended fund
 * whose Classify field is blank falls through to a stock type. Membership in this catalog is a
 * definitive "is a fund" signal that fixes the misclassification, and the same data backs an offline
 * fund search. The list is large but static within a day, so it is fetched once and cached.
 *
 * @author RollW
 */
@Component
class EastMoneyFundCatalog(
    private val httpClient: ExternalHttpClient,
    private val fileCache: FundCatalogFileCache,
    private val sourceHealth: MarketSourceHealth,
) {

    private val log = LoggerFactory.getLogger(EastMoneyFundCatalog::class.java)
    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    // A single cache slot holding the parsed list; the daily TTL refreshes it without a restart, and
    // a load failure is not cached so the next call retries rather than serving an empty catalog.
    private val cache: Cache<String, Map<String, FundCatalogEntry>> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(CACHE_TTL_HOURS))
        .build()

    /**
     * Whether [code] is a known off-exchange fund code.
     */
    fun isFund(code: String): Boolean {
        val entry = entries()[code] ?: return false
        return segmentOf(entry) == FundCatalogSegment.OPEN_ENDED
    }

    /**
     * Returns the catalog entry for [code], or null when it is not a known fund.
     */
    fun lookup(code: String): FundCatalogEntry? {
        return entries()[code]
    }

    /**
     * Returns funds whose code or name contains [keyword], up to [limit]. Backs an offline fund
     * search that does not depend on the suggest API tagging a fund correctly.
     */
    fun search(keyword: String, limit: Int): List<FundCatalogEntry> {
        if (keyword.isBlank() || limit <= 0) {
            return emptyList()
        }
        val needle = keyword.trim()
        return entries().values.asSequence()
            .filter { entry -> segmentOf(entry) == FundCatalogSegment.OPEN_ENDED }
            .filter { it.code.contains(needle) || it.name.contains(needle) }
            .take(limit)
            .toList()
    }

    fun page(
        segment: FundCatalogSegment,
        offset: Int,
        limit: Int,
    ): List<FundCatalogEntry> {
        if (offset < 0 || limit <= 0) {
            return emptyList()
        }
        return entries().values.asSequence()
            .filter { entry -> segmentOf(entry) == segment }
            .drop(offset)
            .take(limit)
            .toList()
    }

    fun size(segment: FundCatalogSegment): Int = entries().values.count { entry -> segmentOf(entry) == segment }

    private fun segmentOf(entry: FundCatalogEntry): FundCatalogSegment {
        val isExchangeCode = entry.code.startsWith(SHENZHEN_EXCHANGE_FUND_PREFIX) ||
                entry.code.startsWith(SHANGHAI_EXCHANGE_FUND_PREFIX)
        val isEtfName = entry.name.contains(ETF_MARKER, ignoreCase = true) &&
                !entry.name.contains(ETF_FEEDER_MARKER)
        return if (isExchangeCode && isEtfName) {
            FundCatalogSegment.EXCHANGE_TRADED
        } else {
            FundCatalogSegment.OPEN_ENDED
        }
    }

    private fun entries(): Map<String, FundCatalogEntry> {
        val loaded = cache.get(CACHE_KEY) { load() }
        // A failed load returns an empty map; do not cache it, so the next call retries the fetch.
        if (loaded.isEmpty()) {
            cache.invalidate(CACHE_KEY)
        }
        return loaded
    }

    private fun load(): Map<String, FundCatalogEntry> {
        fileCache.readFresh(CACHE_TTL)?.let {
            return parse(it)
        }
        val refreshed = fetchFromUpstream()
        if (refreshed != null) {
            fileCache.write(refreshed.body)
            return refreshed.entries
        }
        return parseCachedOrEmpty()
    }

    private fun fetchFromUpstream(): LoadedCatalog? {
        val permit = sourceHealth.tryAcquire(SOURCE_NAME) ?: return null
        return try {
            val body = rateLimiter.throttled {
                httpClient.get(permit.requestContext)
                    .uri(FUND_LIST_URL)
                    .retrieve()
                    .body(String::class.java)
                    .orEmpty()
            }
            val entries = parse(body)
            if (entries.size < MINIMUM_EXPECTED_ENTRY_COUNT) {
                sourceHealth.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
                null
            } else {
                sourceHealth.recordSuccess(permit)
                LoadedCatalog(body, entries)
            }
        } catch (cause: RuntimeException) {
            sourceHealth.recordFailure(permit)
            log.warn("Failed to fetch fund catalog from {}", FUND_LIST_URL, cause)
            null
        }
    }

    private fun parseCachedOrEmpty(): Map<String, FundCatalogEntry> {
        val cached = fileCache.readStale() ?: return emptyMap()
        return parse(cached)
    }

    /**
     * Parses the `var r=[[...]]` array literal. Each row is `[code, pinyinAbbr, name, category,
     * pinyinFull]`; only code, name and category are kept. Parsing is positional and defensive so a
     * malformed row is skipped rather than aborting the whole catalog.
     */
    private fun parse(body: String): Map<String, FundCatalogEntry> {
        val start = body.indexOf('[')
        val end = body.lastIndexOf(']')
        if (start < 0 || end <= start) {
            return emptyMap()
        }
        val result = LinkedHashMap<String, FundCatalogEntry>()
        var index = start
        while (true) {
            val rowStart = body.indexOf('[', index + 1)
            if (rowStart < 0 || rowStart >= end) {
                break
            }
            val rowEnd = body.indexOf(']', rowStart)
            if (rowEnd < 0) {
                break
            }
            val fields = body.substring(rowStart + 1, rowEnd)
                .split(',')
                .map { it.trim().trim('"') }
            if (fields.size >= 4 && fields[0].isNotEmpty()) {
                val code = fields[0]
                result[code] = FundCatalogEntry(code = code, name = fields[2], category = fields[3])
            }
            index = rowEnd
        }
        log.info("Loaded {} funds into the catalog", result.size)
        return result
    }

    private data class LoadedCatalog(
        val body: String,
        val entries: Map<String, FundCatalogEntry>,
    )

    companion object {
        const val SOURCE_NAME = "eastmoney-fund-catalog"

        private const val FUND_LIST_URL = "https://fund.eastmoney.com/js/fundcode_search.js"
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 300L
        private const val CACHE_KEY = "all"
        private const val CACHE_TTL_HOURS = 12L
        private const val MINIMUM_EXPECTED_ENTRY_COUNT = 1_000
        private const val SHENZHEN_EXCHANGE_FUND_PREFIX = "1"
        private const val SHANGHAI_EXCHANGE_FUND_PREFIX = "5"
        private const val ETF_MARKER = "ETF"
        private const val ETF_FEEDER_MARKER = "联接"
        private val CACHE_TTL = Duration.ofHours(CACHE_TTL_HOURS)
    }
}
