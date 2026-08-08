package com.lamprism.stoxio.market.news.collector.finnhub

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import com.lamprism.stoxio.market.news.NewsErrorCode
import com.lamprism.stoxio.market.upstream.finnhub.FinnHubClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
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
 * Parsing is defensive: a missing item field skips that item. An unreadable source response is
 * reported as an upstream failure so source health can fail over cleanly.
 *
 * @author RollW
 */
@Service
class FinnHubNewsCollector(
    private val client: FinnHubClient,
    private val objectMapper: ObjectMapper,
    private val identifierGenerator: IdentifierGenerator,
    private val configProvider: ConfigProvider,
    private val clock: Clock,
) : NewsCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category in SUPPORTED_CATEGORIES && isEnabled()

    override fun fetchInstrumentNews(
        instrumentCode: String,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> {
        val apiKey = apiKey() ?: return emptyList()
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val to = LocalDate.now(clock.withZone(ZoneOffset.UTC))
        val from = to.minusDays(COMPANY_NEWS_WINDOW_DAYS)
        val body = client.getCompanyNews(
            instrumentCode,
            from.format(DATE_FORMAT),
            to.format(DATE_FORMAT),
            apiKey,
            context,
        )
            ?: unavailable()
        return parse(body, NewsCategory.STOCK, instrumentCode).take(safeLimit)
    }

    override fun fetchCategoryNews(
        category: NewsCategory,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> {
        val apiKey = apiKey() ?: return emptyList()
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val body = client.getMarketNews(FINNHUB_CATEGORY_GENERAL, apiKey, context) ?: unavailable()
        return parse(body, category, null).take(safeLimit)
    }

    private fun parse(body: String, category: NewsCategory, symbol: String?): List<MarketNews> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: unavailable()
        if (!root.isArray) {
            unavailable()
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
            instrumentId = symbol,
            title = title,
            summary = summary,
            content = summary,
            source = if (publisher.isEmpty()) sourceName else "$sourceName/$publisher",
            url = url,
            publishedAt = parsePublishedAt(node.path("datetime").asLong(0L)),
        )
    }

    private fun parsePublishedAt(epochSeconds: Long): Instant {
        if (epochSeconds <= 0) {
            return Instant.now()
        }
        return Instant.ofEpochSecond(epochSeconds)
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED] &&
                !apiKey().isNullOrBlank()
    }

    private fun apiKey(): String? {
        return configProvider[MarketSourceConfigKeys.FINNHUB_API_KEY, MarketSourceConfigKeys.DEFAULT_BLANK]
            .takeIf { it.isNotBlank() }
    }

    private fun unavailable(): Nothing {
        throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val SOURCE_NAME = "finnhub"
        private const val MAX_ITEMS = 100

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
