package com.lamprism.stoxio.market.news.collector.cninfo

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import com.lamprism.stoxio.market.news.NewsErrorCode
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Collects Chinese issuer disclosures from CNINFO.
 *
 * @author RollW
 */
@Service
class CninfoAnnouncementCollector(
    private val client: CninfoAnnouncementClient,
    private val objectMapper: ObjectMapper,
    private val identifierGenerator: IdentifierGenerator,
) : NewsCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean {
        return category in SUPPORTED_CATEGORIES
    }

    override fun fetchInstrumentNews(
        instrumentCode: String,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> {
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val stockParameter = CninfoStockFormat.stockParameter(instrumentCode) ?: return emptyList()
        val endDate = LocalDate.now(CN_ZONE)
        val startDate = endDate.minusDays(LOOKBACK_DAYS)
        val body = client.searchStockAnnouncements(
            stockParameter,
            startDate,
            endDate,
            safeLimit,
            context,
        ) ?: unavailable()
        val announcements = runCatching { objectMapper.readTree(body) }
            .getOrNull()
            ?.path("announcements")
            ?: unavailable()
        if (!announcements.isArray) {
            unavailable()
        }
        return announcements.mapNotNull { node -> parseAnnouncement(node, instrumentCode) }.take(safeLimit)
    }

    override fun fetchCategoryNews(
        category: NewsCategory,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> {
        return emptyList()
    }

    private fun parseAnnouncement(node: JsonNode, requestedSymbol: String): MarketNews? {
        val title = node.path("announcementTitle").asString("").trim()
        if (title.isEmpty()) {
            return null
        }
        val symbol = node.path("secCode").asString("").trim().ifEmpty { requestedSymbol }
        val adjunctUrl = node.path("adjunctUrl").asString("").trim()
        return MarketNews(
            id = identifierGenerator.nextId(),
            category = NewsCategory.ANNOUNCEMENT,
            instrumentId = symbol,
            title = title,
            summary = title,
            content = title,
            source = SOURCE_NAME,
            url = urlOf(adjunctUrl),
            publishedAt = publishedAt(node.path("announcementTime").asLong(0L)),
        )
    }

    private fun urlOf(adjunctUrl: String): String? {
        if (adjunctUrl.isBlank()) {
            return null
        }
        if (adjunctUrl.startsWith("http://") || adjunctUrl.startsWith("https://")) {
            return adjunctUrl
        }
        return "$STATIC_BASE/$adjunctUrl"
    }

    private fun publishedAt(epochMillis: Long): Instant {
        if (epochMillis > 0L) {
            return Instant.ofEpochMilli(epochMillis)
        }
        return LocalDate.now(CN_ZONE).atStartOfDay(CN_ZONE).toInstant()
    }

    private fun unavailable(): Nothing {
        throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val SOURCE_NAME = "cninfo"
        private const val LOOKBACK_DAYS = 180L
        private const val MAX_ITEMS = 50
        private const val STATIC_BASE = "https://static.cninfo.com.cn"
        private val CN_ZONE = ZoneId.of("Asia/Shanghai")
        private val SUPPORTED_CATEGORIES = setOf(
            NewsCategory.STOCK,
            NewsCategory.ANNOUNCEMENT,
        )
    }
}
