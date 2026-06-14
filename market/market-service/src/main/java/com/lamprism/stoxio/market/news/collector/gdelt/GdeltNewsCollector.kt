package com.lamprism.stoxio.market.news.collector.gdelt

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.collector.MarketSourceConfigKeys
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Collects global news from the GDELT DOC 2.0 search API.
 *
 * GDELT is keyless and broad: a free-text query covers per-symbol news (the company name) and macro
 * topics. The feed gives only a headline, URL and source domain — there is no body — so the headline
 * is stored as both title and content; a follow-up article fetch is intentionally skipped to respect
 * GDELT's tight rate limit (the client already paces at one request per 5 seconds).
 *
 * Parsing is defensive: an article without a title or URL is skipped, and an unreadable body yields
 * an empty list. The collector stands down when the overseas master switch is off.
 *
 * @author RollW
 */
@Service
class GdeltNewsCollector(
    private val client: GdeltClient,
    private val objectMapper: ObjectMapper,
    private val identifierGenerator: IdentifierGenerator,
    private val configProvider: ConfigProvider,
    private val configKeys: MarketSourceConfigKeys,
) : NewsCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category in SUPPORTED_CATEGORIES && isEnabled()

    override fun fetchStockNews(symbol: String, limit: Int): List<MarketNews> {
        return fetch(symbol, NewsCategory.STOCK, symbol, limit)
    }

    override fun fetchCategoryNews(category: NewsCategory, limit: Int): List<MarketNews> {
        return fetch(queryFor(category), category, null, limit)
    }

    private fun fetch(query: String, category: NewsCategory, symbol: String?, limit: Int): List<MarketNews> {
        if (!isEnabled()) {
            return emptyList()
        }
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val body = client.searchArticles(query) ?: return emptyList()
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyList()
        val articles = root.path("articles")
        if (!articles.isArray) {
            return emptyList()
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
            symbol = symbol,
            title = title,
            summary = summarize(title),
            // GDELT returns no body, so the headline stands in as content; the URL links to the full
            // article and the source domain identifies the publisher.
            content = title,
            source = if (domain.isEmpty()) SOURCE_NAME else "$SOURCE_NAME/$domain",
            url = url,
            publishedAt = parseSeenDate(node.path("seendate").asString("")),
        )
    }

    private fun summarize(content: String): String {
        return if (content.length <= SUMMARY_MAX_CHARS) {
            content
        } else {
            content.take(SUMMARY_MAX_CHARS).trimEnd() + "..."
        }
    }

    /**
     * Parses GDELT's compact `seendate` (for example "20260614T120000Z"), falling back to now when it
     * is absent or malformed so an article with a bad date is still kept.
     */
    private fun parseSeenDate(raw: String): OffsetDateTime {
        if (raw.isBlank()) {
            return OffsetDateTime.now()
        }
        return runCatching {
            // The trailing Z is a literal in the pattern, so parse the local date-time and pin it to
            // UTC, which is the zone GDELT reports seendate in.
            LocalDateTime.parse(raw, SEEN_DATE_FORMAT).atOffset(ZoneOffset.UTC)
        }.getOrElse { OffsetDateTime.now() }
    }

    private fun queryFor(category: NewsCategory): String = when (category) {
        NewsCategory.GENERAL -> "financial markets"
        NewsCategory.INTERNATIONAL -> "global economy"
        else -> "financial markets"
    }

    private fun isEnabled(): Boolean {
        return configProvider[configKeys.overseasEnabled, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    companion object {
        private const val SOURCE_NAME = "gdelt"
        private const val MAX_ITEMS = 75
        private const val SUMMARY_MAX_CHARS = 120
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
