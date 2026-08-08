package com.lamprism.stoxio.market.news.collector

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import com.lamprism.stoxio.market.news.NewsErrorCode
import com.lamprism.stoxio.market.news.collector.eastmoney.EastMoneyNewsClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Collects market news from EastMoney.
 *
 * EastMoney is the upstream behind AKShare's stock_news_em and the related news feeds this
 * subdomain replaces. Per-symbol news is fetched by passing the stock code as the search keyword,
 * exactly as stock_news_em does; category news maps each category to a stable search term that the
 * EastMoney feed understands, which mirrors the keyword routing AKShare performs before calling the
 * same endpoint.
 *
 * Parsing is defensive: the EastMoney news payload shape is not contractually stable, so a missing
 * or malformed item field yields a skipped item. A missing source response is reported as an
 * upstream failure so source health can fail over cleanly.
 *
 * @author RollW
 */
@Service
class EastMoneyNewsCollector(
    private val client: EastMoneyNewsClient,
    private val objectMapper: ObjectMapper,
    private val identifierGenerator: IdentifierGenerator,
) : NewsCollector {

    override val sourceName: String get() = "eastmoney"

    override fun supports(category: NewsCategory): Boolean =
        category in SUPPORTED_CATEGORIES

    override fun fetchInstrumentNews(
        instrumentCode: String,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> =
        fetch(
            keyword = instrumentCode,
            category = NewsCategory.STOCK,
            instrumentCode = instrumentCode,
            limit = limit,
            context = context,
        )

    override fun fetchCategoryNews(
        category: NewsCategory,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> =
        fetch(
            keyword = keywordFor(category),
            category = category,
            instrumentCode = null,
            limit = limit,
            context = context,
        )

    private fun fetch(
        keyword: String,
        category: NewsCategory,
        instrumentCode: String?,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> {
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val body = runCatching {
            client.searchNews(keyword, safeLimit, context)
        }.getOrElse { cause ->
            unavailable(cause)
        }
        val items = parse(body, category, instrumentCode).take(safeLimit)
        logger.info("EastMoney news parsed for keyword '{}': {} items", keyword, items.size)
        return items
    }

    private fun parse(body: String, category: NewsCategory, instrumentCode: String?): List<MarketNews> {
        val items = readItems(body) ?: unavailable()
        return items.mapNotNull { node -> parseItem(node, category, instrumentCode) }
    }

    private fun parseItem(node: JsonNode, category: NewsCategory, instrumentCode: String?): MarketNews? {
        val title = NewsSnippetCleaner.clean(node.path("title").asString("").trim())
        if (title.isEmpty()) {
            return null
        }
        val searchSnippet = NewsSnippetCleaner.clean(node.path("content").asString("").trim())
        val url = resolveUrl(node)
        val content = searchSnippet.ifEmpty { title }
        return MarketNews(
            id = identifierGenerator.nextId(),
            category = category,
            instrumentId = instrumentCode,
            title = title,
            summary = content,
            content = content,
            source = sourceName,
            url = url,
            publishedAt = parsePublishedAt(node.path("date").asString("")),
        )
    }

    /**
     * Resolves the article detail URL, preferring the upstream "url" field and falling back to a
     * URL built from the article "code".
     *
     * The detail URL must be https: EastMoney serves the http article path as a 302 to the https
     * one, and the shared RestClient (JDK HttpClient, redirect policy NEVER) does not follow that
     * cross-scheme redirect, so an http URL yields an empty body and the body fetch silently falls
     * back to the summary. Forcing https avoids the redirect entirely and is what made content equal
     * summary before this fix.
     */
    private fun resolveUrl(node: JsonNode): String? {
        val raw = node.path("url").asString("").trim()
        val candidate = raw.ifEmpty {
            val code = node.path("code").asString("").trim()
            if (code.isEmpty()) {
                return null
            }
            "https://finance.eastmoney.com/a/$code.html"
        }
        return forceHttps(candidate)
    }

    /** Upgrades an http EastMoney URL to https so the 302-to-https redirect never has to be followed. */
    private fun forceHttps(url: String): String =
        if (url.startsWith("http://")) {
            "https://" + url.removePrefix("http://")
        } else {
            url
        }

    /**
     * Parses an EastMoney timestamp, falling back to now when it is absent or malformed so an item
     * with a bad date is still kept rather than discarded.
     */
    private fun parsePublishedAt(raw: String): Instant {
        if (raw.isBlank()) {
            return Instant.now()
        }
        return runCatching {
            LocalDateTime.parse(raw, TIMESTAMP_FORMAT).atOffset(EASTMONEY_OFFSET).toInstant()
        }.getOrElse { Instant.now() }
    }

    private fun readItems(body: String): List<JsonNode>? {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return null
        val list = root.path("result").path("cmsArticleWebOld")
        return if (list.isArray) list.toList() else null
    }

    /**
     * Maps a category to the EastMoney search keyword that surfaces that kind of news.
     *
     * The lowercased category name is a stable ASCII keyword the search feed accepts; the routing
     * lives here rather than in callers so a future per-category term tweak stays local.
     */
    private fun keywordFor(category: NewsCategory): String = category.name.lowercase()

    private fun unavailable(): Nothing {
        throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE)
    }

    private fun unavailable(cause: Throwable): Nothing {
        throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE, cause)
    }

    companion object {
        private val logger = LoggerFactory.getLogger(EastMoneyNewsCollector::class.java)
        private const val MAX_ITEMS = 100
        private val EASTMONEY_OFFSET: ZoneOffset = ZoneOffset.ofHours(8)
        private val TIMESTAMP_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

        private val SUPPORTED_CATEGORIES = setOf(
            NewsCategory.GENERAL,
            NewsCategory.STOCK,
            NewsCategory.MARKET,
            NewsCategory.ANNOUNCEMENT,
            NewsCategory.RESEARCH,
        )
    }
}
