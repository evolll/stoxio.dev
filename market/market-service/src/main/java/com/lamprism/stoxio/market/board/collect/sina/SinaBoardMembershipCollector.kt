package com.lamprism.stoxio.market.board.collect.sina

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.collect.BoardMembershipCollector
import com.lamprism.stoxio.market.board.collect.RawBoardMembership
import java.time.Duration
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Sina Finance board membership fallback for A-share stocks.
 *
 * @author RollW
 */
@Component
@Order(30)
class SinaBoardMembershipCollector(
    private val client: SinaBoardClient,
    objectMapper: ObjectMapper,
) : BoardMembershipCollector {

    private val parser = SinaBoardParser(objectMapper)

    private val indexCache: Cache<String, Map<String, List<RawBoardMembership>>> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(CACHE_TTL_HOURS))
        .maximumSize(1)
        .build()

    override val sourceName: String get() = SOURCE_NAME

    override fun collect(id: InstrumentId): List<RawBoardMembership> {
        if (id.type != InstrumentType.STOCK || id.region != Region.CN) {
            return emptyList()
        }
        val cached = indexCache.getIfPresent(INDEX_CACHE_KEY)
        if (cached != null) {
            return cached[id.code] ?: emptyList()
        }
        val index = buildIndex()
        if (index.isNotEmpty()) {
            indexCache.put(INDEX_CACHE_KEY, index)
        }
        return index[id.code] ?: emptyList()
    }

    private fun buildIndex(): Map<String, List<RawBoardMembership>> {
        val nodes = parser.parseNodes(client.getNodes())
        if (nodes.isEmpty()) {
            return emptyMap()
        }
        val index = LinkedHashMap<String, MutableList<RawBoardMembership>>()
        for (node in nodes) {
            // The endpoint ignores a symbol filter parameter, so use one large first page per board
            // instead of a count call plus many pages, then invert board -> stocks into a cache.
            val body = runCatching {
                client.getNodeData(node.code, FIRST_PAGE, NODE_PAGE_SIZE)
            }.getOrNull() ?: continue
            val membership = RawBoardMembership(
                name = node.name,
                sourceCode = node.code,
                type = node.type,
            )
            for (stockCode in parser.parseStockCodes(body)) {
                index.computeIfAbsent(stockCode) { mutableListOf() }.add(membership)
            }
        }
        return index.mapValues { (_, rows) -> rows.toList() }
    }

    companion object {
        private const val SOURCE_NAME = "sina-board"
        private const val INDEX_CACHE_KEY = "cn-a-board-membership"
        private const val FIRST_PAGE = 1
        private const val NODE_PAGE_SIZE = 5_000
        private const val CACHE_TTL_HOURS = 12L
    }
}
