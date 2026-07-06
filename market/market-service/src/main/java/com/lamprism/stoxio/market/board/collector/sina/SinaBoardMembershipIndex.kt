package com.lamprism.stoxio.market.board.collector.sina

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
 * Cached inverted index from Sina board nodes to A-share stock memberships.
 *
 * @author RollW
 */
@Component
class SinaBoardMembershipIndex(
    private val client: SinaBoardClient,
    objectMapper: ObjectMapper,
    @param:Qualifier("mainScheduledExecutorService") private val executor: Executor,
) {

    private val parser = SinaBoardParser(objectMapper)
    private val logger = LoggerFactory.getLogger(SinaBoardMembershipIndex::class.java)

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
        logger.info("Sina board membership index cache miss; building in background")
        try {
            executor.execute {
                rebuildIndexCache()
            }
        } catch (cause: RuntimeException) {
            indexBuildInProgress.set(false)
            failureCache.put(INDEX_CACHE_KEY, true)
            logger.warn("Failed to dispatch Sina board membership index build", cause)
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
            logger.warn("Sina board membership index build failed", cause)
        } finally {
            indexBuildInProgress.set(false)
        }
    }

    private fun buildIndex(): Map<String, List<RawBoardMembership>> {
        val nodes = runCatching { parser.parseNodes(client.getNodes()) }
            .onFailure { cause -> logger.warn("Failed to fetch Sina board nodes", cause) }
            .getOrDefault(emptyList())
        if (nodes.isEmpty()) {
            return emptyMap()
        }
        val index = LinkedHashMap<String, MutableList<RawBoardMembership>>()
        var successfulFetches = 0
        var initialFailures = 0
        for (node in nodes) {
            val body = runCatching {
                client.getNodeData(node.code, FIRST_PAGE, NODE_PAGE_SIZE)
            }.onFailure { cause ->
                logger.warn("Failed to fetch Sina board node {}", node.code, cause)
            }.getOrNull()
            if (body == null) {
                if (successfulFetches == 0) {
                    initialFailures++
                    if (initialFailures >= MAX_INITIAL_FAILURES) {
                        logger.warn(
                            "Sina board index build stopped after {} initial failures; backing off for {} minutes",
                            initialFailures,
                            FAILURE_BACKOFF_MINUTES,
                        )
                        break
                    }
                }
                continue
            }
            successfulFetches++
            val membership = RawBoardMembership(
                name = node.name,
                code = node.code,
                type = node.type,
            )
            for (stockCode in parser.parseStockCodes(body)) {
                index.computeIfAbsent(stockCode) { mutableListOf() }.add(membership)
            }
        }
        return index.mapValues { (_, rows) -> rows.toList() }
    }

    companion object {
        private const val INDEX_CACHE_KEY = "cn-a-board-membership"
        private const val FIRST_PAGE = 1
        private const val NODE_PAGE_SIZE = 5_000
        private const val CACHE_TTL_HOURS = 12L
        private const val FAILURE_BACKOFF_MINUTES = 15L
        private const val MAX_INITIAL_FAILURES = 3
    }
}
