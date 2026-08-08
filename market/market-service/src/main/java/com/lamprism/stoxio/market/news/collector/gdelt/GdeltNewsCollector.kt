package com.lamprism.stoxio.market.news.collector.gdelt

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import com.lamprism.stoxio.market.news.NewsErrorCode
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Collects global news from the GDELT DOC 2.0 search API.
 *
 * GDELT is keyless and broad: a free-text query covers per-instrument news and macro
 * topics. Search results are scoped to English and Chinese via `sourcelang` filter. The API gives
 * only a headline, URL and source domain; full article extraction is handled by the shared news
 * pipeline after deduplication and final limiting.
 *
 * Parsing is defensive: an article without a title or URL is skipped. An unreadable source response
 * is reported as an upstream failure so source health can fail over cleanly. The collector stands
 * down when the overseas master switch is off.
 *
 * @author RollW
 */
@Service
class GdeltNewsCollector(
    private val client: GdeltClient,
    private val objectMapper: ObjectMapper,
    private val identifierGenerator: IdentifierGenerator,
    private val configProvider: ConfigProvider,
) : NewsCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category in SUPPORTED_CATEGORIES && isEnabled()

    override fun fetchInstrumentNews(
        instrumentCode: String,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> {
        return fetch(instrumentCode, NewsCategory.STOCK, instrumentCode, limit, context)
    }

    override fun fetchCategoryNews(
        category: NewsCategory,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> {
        return fetch(queryFor(category), category, null, limit, context)
    }

    private fun fetch(
        query: String,
        category: NewsCategory,
        symbol: String?,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> {
        if (!isEnabled()) {
            return emptyList()
        }
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val body = client.searchArticles(query, context) ?: unavailable()
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: unavailable()
        val articles = root.path("articles")
        if (!articles.isArray) {
            unavailable()
        }
        return articles.mapNotNull { node -> parseArticle(node, category, symbol) }.take(safeLimit)
    }

    private fun parseArticle(node: JsonNode, category: NewsCategory, symbol: String?): MarketNews? {
        val title = node.path("title").asString("").trim()
        if (title.isEmpty()) {
            return null
        }
        val url = node.path("url").asString("").trim().ifEmpty { return null }
        val domain = node.path("domain").asString("").trim()
        return MarketNews(
            id = identifierGenerator.nextId(),
            category = category,
            instrumentId = symbol,
            title = title,
            summary = title,
            content = title,
            source = if (domain.isEmpty()) SOURCE_NAME else "$SOURCE_NAME/$domain",
            url = url,
            publishedAt = parseSeenDate(node.path("seendate").asString("")),
        )
    }

    /**
     * Parses GDELT's compact `seendate` (for example "20260614T120000Z"), falling back to now when it
     * is absent or malformed so an article with a bad date is still kept.
     */
    private fun parseSeenDate(raw: String): Instant {
        if (raw.isBlank()) {
            return Instant.now()
        }
        return runCatching {
            // The trailing Z is a literal in the pattern, so parse the local date-time and pin it to
            // UTC, which is the zone GDELT reports seendate in.
            LocalDateTime.parse(raw, SEEN_DATE_FORMAT).atOffset(ZoneOffset.UTC).toInstant()
        }.getOrElse { Instant.now() }
    }

    private fun queryFor(category: NewsCategory): String = when (category) {
        NewsCategory.GENERAL -> "financial markets"
        NewsCategory.INTERNATIONAL -> "global economy"
        else -> "financial markets"
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    private fun unavailable(): Nothing {
        throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val SOURCE_NAME = "gdelt"
        private const val MAX_ITEMS = 75

        // GDELT seendate is basic ISO without separators, e.g. 20260614T120000Z (UTC).
        private val SEEN_DATE_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ENGLISH)

        private val SUPPORTED_CATEGORIES = setOf(
            NewsCategory.GENERAL,
            NewsCategory.INTERNATIONAL,
            NewsCategory.STOCK,
        )
    }
}
