package com.lamprism.stoxio.market.news.collector

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import com.lamprism.stoxio.market.news.collector.EastMoneyNewsCollector.Companion.SUMMARY_MAX_CHARS
import com.lamprism.stoxio.market.news.collector.eastmoney.EastMoneyNewsClient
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
 * or malformed field yields a skipped item and an unreadable body yields an empty list rather than
 * an exception. One bad upstream payload must not abort collection.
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

    override fun fetchStockNews(symbol: String, limit: Int): List<MarketNews> =
        // The stock code is the search keyword for per-symbol news, matching stock_news_em.
        fetch(keyword = symbol, category = NewsCategory.STOCK, symbol = symbol, limit = limit)

    override fun fetchCategoryNews(category: NewsCategory, limit: Int): List<MarketNews> =
        // Category news is not tied to one instrument, so the stored symbol stays null.
        fetch(keyword = keywordFor(category), category = category, symbol = null, limit = limit)

    private fun fetch(keyword: String, category: NewsCategory, symbol: String?, limit: Int): List<MarketNews> {
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val body = runCatching {
            client.searchNews(keyword, safeLimit)
        }.onFailure { e ->
            logger.warn("EastMoney news API failed for keyword '{}': {}", keyword, e.message)
        }.getOrNull() ?: return emptyList()
        val items = parse(body, category, symbol).take(safeLimit)
        logger.info("EastMoney news parsed for keyword '{}': {} items", keyword, items.size)
        return items
    }

    private fun parse(body: String, category: NewsCategory, symbol: String?): List<MarketNews> {
        val items = readItems(body) ?: return emptyList()
        return items.mapNotNull { node -> parseItem(node, category, symbol) }
    }

    private fun parseItem(node: JsonNode, category: NewsCategory, symbol: String?): MarketNews? {
        val title = stripHighlight(node.path("title").asString("").trim())
        if (title.isEmpty()) {
            return null
        }
        // The search payload's "content" is only the article's opening paragraph, not a real
        // abstract, so it is treated as a fallback body rather than the summary directly.
        val searchSnippet = stripHighlight(node.path("content").asString("").trim())
        val url = resolveUrl(node)
        val content = url
            ?.let { fetchFullContent(it, searchSnippet) }
            ?: searchSnippet
        return MarketNews(
            id = identifierGenerator.nextId(),
            category = category,
            symbol = symbol,
            title = title,
            // The summary is derived from the final content so it is always a short, consistent
            // preview of what was stored. Deriving it here means it can never silently diverge from
            // content, and for a short flash item where the body is a single sentence the two being
            // equal is the true state of the article rather than a fetch failure.
            summary = summarize(content),
            content = content,
            source = sourceName,
            url = url,
            publishedAt = parsePublishedAt(node.path("date").asString("")),
        )
    }

    /**
     * Fetches the full article body from the URL, returning null when the page yields no readable
     * body so the caller can fall back to the search snippet.
     *
     * A single warn is logged only when every extraction strategy has failed (fetch error or no
     * readable container), which is the one case worth surfacing; the normal snippet fallback for a
     * genuinely short flash item is no longer logged, so the per-article warn noise stays low.
     */
    private fun fetchFullContent(url: String, fallback: String): String? {
        val body = runCatching { client.fetchArticleContent(url) }
            .getOrElse { e ->
                logger.warn("EastMoney article fetch failed for {}: {}, falls back to {}-char snippet", url, e.message, fallback.length)
                return null
            }
        if (body.isNullOrEmpty()) {
            logger.warn(
                "EastMoney article body unreadable for {} (no content after extraction), falls back to {}-char snippet",
                url,
                fallback.length,
            )
            return null
        }
        return body
    }

    /**
     * Builds a short summary from the full content: the first paragraph, capped at [SUMMARY_MAX_CHARS]
     * so the preview stays scannable. Long articles get a clearly shorter abstract than their body,
     * while genuinely short flash items keep their single sentence as both content and summary.
     */
    private fun summarize(content: String): String {
        val firstParagraph = content
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: content.trim()
        return if (firstParagraph.length <= SUMMARY_MAX_CHARS) {
            firstParagraph
        } else {
            firstParagraph.take(SUMMARY_MAX_CHARS).trimEnd() + "..."
        }
    }

    /**
     * Strips highlight tags and normalizes whitespace from EastMoney search results.
     * AKShare does the same cleanup in stock_news_em.
     */
    private fun stripHighlight(text: String): String =
        text
            .replace("<em>", "")
            .replace("</em>", "")
            .replace("　", "")
            .replace("\r\n", " ")
            .replace("\\s+".toRegex(), " ")
            .trim()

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
            LocalDateTime.parse(raw, TIMESTAMP_FORMAT).atOffset(ZoneOffset.UTC).toInstant()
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

    companion object {
        private val logger = LoggerFactory.getLogger(EastMoneyNewsCollector::class.java)
        private const val MAX_ITEMS = 100
        private const val SUMMARY_MAX_CHARS = 120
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
