package com.lamprism.stoxio.market.board.collector.sws

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import java.time.Duration
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Cached inverted index from official SWS 2021 first-level industry components to A-share stocks.
 *
 * @author RollW
 */
@Component
class SwsBoardMembershipIndex(
    private val client: SwsBoardClient,
    objectMapper: ObjectMapper,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
) {

    private val parser = SwsBoardParser(objectMapper)
    private val logger = LoggerFactory.getLogger(SwsBoardMembershipIndex::class.java)

    private val indexCache: Cache<String, Map<String, List<RawBoardMembership>>> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(CACHE_TTL_HOURS))
        .maximumSize(1)
        .build()

    private val failureCache: Cache<String, Boolean> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(FAILURE_BACKOFF_MINUTES))
        .maximumSize(1)
        .build()

    private val indexBuildLock = Any()
    private val indexBuildInProgress = AtomicBoolean(false)

    fun membershipsOf(id: InstrumentId): List<RawBoardMembership> {
        if (id.type != InstrumentType.STOCK || id.region != Region.CN) {
            return emptyList()
        }
        val cached = indexCache.getIfPresent(INDEX_CACHE_KEY)
        if (cached != null) {
            return cached[id.code] ?: emptyList()
        }
        if (failureCache.getIfPresent(INDEX_CACHE_KEY) == true) {
            return emptyList()
        }
        scheduleIndexBuild()
        return emptyList()
    }

    private fun scheduleIndexBuild() {
        if (failureCache.getIfPresent(INDEX_CACHE_KEY) == true) {
            return
        }
        if (!indexBuildInProgress.compareAndSet(false, true)) {
            return
        }
        logger.info("SWS board membership index cache miss; building in background")
        try {
            executor.execute {
                rebuildIndexCache()
            }
        } catch (cause: RuntimeException) {
            indexBuildInProgress.set(false)
            failureCache.put(INDEX_CACHE_KEY, true)
            logger.warn("Failed to dispatch SWS board membership index build", cause)
        }
    }

    private fun rebuildIndexCache() {
        try {
            synchronized(indexBuildLock) {
                if (indexCache.getIfPresent(INDEX_CACHE_KEY) != null) {
                    return@synchronized
                }
                if (failureCache.getIfPresent(INDEX_CACHE_KEY) == true) {
                    return@synchronized
                }
                val built = buildIndex()
                if (built.isNotEmpty()) {
                    indexCache.put(INDEX_CACHE_KEY, built)
                    failureCache.invalidate(INDEX_CACHE_KEY)
                } else {
                    failureCache.put(INDEX_CACHE_KEY, true)
                }
            }
        } catch (cause: Exception) {
            failureCache.put(INDEX_CACHE_KEY, true)
            logger.warn("SWS board membership index build failed", cause)
        } finally {
            indexBuildInProgress.set(false)
        }
    }

    private fun buildIndex(): Map<String, List<RawBoardMembership>> {
        val index = LinkedHashMap<String, MutableList<RawBoardMembership>>()
        var successfulFetches = 0
        var initialFailures = 0
        var failedFetches = 0
        for (industry in Sws2021IndustryCatalog.industries()) {
            val body = fetchComponents(industry)
            if (body == null) {
                failedFetches++
                if (successfulFetches == 0) {
                    initialFailures++
                    if (initialFailures >= MAX_INITIAL_FAILURES) {
                        logger.warn(
                            "SWS index build stopped after {} initial failures; backing off for {} minutes",
                            initialFailures,
                            FAILURE_BACKOFF_MINUTES,
                        )
                        break
                    }
                }
                continue
            }
            val stockCodes = try {
                parser.parseStockCodes(body)
            } catch (cause: RuntimeException) {
                failedFetches++
                logger.warn("Failed to parse SWS industry {} response", industry.code, cause)
                if (successfulFetches == 0) {
                    initialFailures++
                    if (initialFailures >= MAX_INITIAL_FAILURES) {
                        logger.warn(
                            "SWS index build stopped after {} initial failures; backing off for {} minutes",
                            initialFailures,
                            FAILURE_BACKOFF_MINUTES,
                        )
                        break
                    }
                }
                continue
            }
            if (stockCodes.isEmpty()) {
                failedFetches++
                logger.warn("SWS industry {} returned no constituents", industry.code)
                continue
            }
            successfulFetches++
            val membership = RawBoardMembership(name = industry.name, code = industry.code)
            for (stockCode in stockCodes) {
                index.computeIfAbsent(stockCode) { mutableListOf() }.add(membership)
            }
        }
        if (failedFetches > 0) {
            logger.warn("Discarding incomplete SWS board membership index with {} failed industries", failedFetches)
            return emptyMap()
        }
        return index.mapValues { (_, rows) -> rows.toList() }
    }

    private fun fetchComponents(industry: Sws2021IndustryCatalog.Industry): String? {
        val result = runCatching { client.getComponents(industry.code) }
        if (result.isFailure) {
            logger.warn("Failed to fetch SWS industry {}", industry.code, result.exceptionOrNull())
        }
        return result.getOrNull()
    }

    companion object {
        private const val INDEX_CACHE_KEY = "cn-a-sws-2021-membership"
        private const val CACHE_TTL_HOURS = 24L
        private const val FAILURE_BACKOFF_MINUTES = 15L
        private const val MAX_INITIAL_FAILURES = 3
    }
}
