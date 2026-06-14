package com.lamprism.stoxio.market.news.collector.finnhub

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.collector.MarketSourceConfigKeys
import com.lamprism.stoxio.market.collector.finnhub.FinnHubClient
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Collects overseas financial news from FinnHub.
 *
 * Per-symbol news uses the free `/company-news` endpoint (North-American companies, up to one year
 * back on the free tier); broad market news uses `/news?category=general`. FinnHub already returns a
 * clean headline plus a real summary and a canonical URL, so unlike the domestic scrapers there is no
 * article-body fetch: the summary is the stored content. The collector stands down when no API key is
 * configured or the overseas switch is off.
 *
 * Parsing is defensive: a missing field skips that item and an unreadable body yields an empty list,
 * so one bad upstream payload never aborts collection.
 *
 * @author RollW
 */
@Service
class FinnHubNewsCollector(
    private val client: FinnHubClient,
    private val objectMapper: ObjectMapper,
    private val identifierGenerator: IdentifierGenerator,
    private val configProvider: ConfigProvider,
    private val configKeys: MarketSourceConfigKeys,
) : NewsCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category in SUPPORTED_CATEGORIES && isEnabled()

    override fun fetchStockNews(symbol: String, limit: Int): List<MarketNews> {
        val apiKey = apiKey() ?: return emptyList()
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val to = LocalDate.now()
        val from = to.minusDays(COMPANY_NEWS_WINDOW_DAYS)
        val body = client.getCompanyNews(symbol, from.format(DATE_FORMAT), to.format(DATE_FORMAT), apiKey)
            ?: return emptyList()
        return parse(body, NewsCategory.STOCK, symbol).take(safeLimit)
    }

    override fun fetchCategoryNews(category: NewsCategory, limit: Int): List<MarketNews> {
        val apiKey = apiKey() ?: return emptyList()
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val body = client.getMarketNews(FINNHUB_CATEGORY_GENERAL, apiKey) ?: return emptyList()
        return parse(body, category, null).take(safeLimit)
    }

    private fun parse(body: String, category: NewsCategory, symbol: String?): List<MarketNews> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyList()
        if (!root.isArray) {
            return emptyList()
        }
        return root.mapNotNull { node -> parseItem(node, category, symbol) }
    }

    private fun parseItem(node: JsonNode, category: NewsCategory, symbol: String?): MarketNews? {
        val title = node.path("headline").asString("").trim()
        if (title.isEmpty()) {
            return null
        }
        val url = node.path("url").asString("").trim().ifEmpty { null }
        val summary = node.path("summary").asString("").trim().ifEmpty { title }
        val publisher = node.path("source").asString("").trim()
        return MarketNews(
            id = identifierGenerator.nextId(),
            category = category,
            symbol = symbol,
            title = title,
            summary = summarize(summary),
            content = summary,
            source = if (publisher.isEmpty()) sourceName else "$sourceName/$publisher",
            url = url,
            publishedAt = parsePublishedAt(node.path("datetime").asLong(0L)),
        )
    }

    private fun summarize(content: String): String {
        val first = content.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: content.trim()
        return if (first.length <= SUMMARY_MAX_CHARS) {
            first
        } else {
            first.take(SUMMARY_MAX_CHARS).trimEnd() + "..."
        }
    }

    private fun parsePublishedAt(epochSeconds: Long): OffsetDateTime {
        if (epochSeconds <= 0) {
            return OffsetDateTime.now()
        }
        return OffsetDateTime.ofInstant(Instant.ofEpochSecond(epochSeconds), ZoneOffset.UTC)
    }

    private fun isEnabled(): Boolean {
        return configProvider[configKeys.overseasEnabled, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED] &&
            !apiKey().isNullOrBlank()
    }

    private fun apiKey(): String? {
        return configProvider[configKeys.finnhubApiKey, MarketSourceConfigKeys.DEFAULT_BLANK]
            .takeIf { it.isNotBlank() }
    }

    companion object {
        private const val SOURCE_NAME = "finnhub"
        private const val MAX_ITEMS = 100
        private const val SUMMARY_MAX_CHARS = 120
        // The free tier serves company news up to one year back.
        private const val COMPANY_NEWS_WINDOW_DAYS = 30L
        private const val FINNHUB_CATEGORY_GENERAL = "general"
        private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

        private val SUPPORTED_CATEGORIES = setOf(
            NewsCategory.GENERAL,
            NewsCategory.MARKET,
            NewsCategory.STOCK,
            NewsCategory.INTERNATIONAL,
        )
    }
}
