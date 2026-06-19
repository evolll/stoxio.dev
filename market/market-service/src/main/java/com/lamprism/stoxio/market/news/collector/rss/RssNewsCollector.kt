package com.lamprism.stoxio.market.news.collector.rss

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.collector.MarketSourceConfigKeys
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.jsoup.nodes.Element
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Collects market news from the major financial outlets' public RSS feeds (CNBC, MarketWatch,
 * Nasdaq) listed in [RssFeedRegistry].
 *
 * These are single-publisher feeds (unlike Google News), so the headline is stored verbatim and the
 * publisher comes from the feed registration rather than a title suffix. Each `<item>` carries only a
 * short `<description>`, so — like the other collectors — the full article body is fetched from the
 * linked page and only the description is kept as a fallback when that fetch yields nothing. The
 * collector stands down when the overseas master switch is off; it needs no API key.
 *
 * Parsing is defensive: an item without a title or link is skipped, and an unreadable feed yields an
 * empty list rather than an exception, so one bad feed never aborts the run.
 *
 * @author RollW
 */
@Service
class RssNewsCollector(
    private val client: RssNewsClient,
    private val identifierGenerator: IdentifierGenerator,
    private val configProvider: ConfigProvider,
    private val configKeys: MarketSourceConfigKeys,
) : NewsCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category in RssFeedRegistry.SUPPORTED_CATEGORIES && isEnabled()

    override fun fetchStockNews(symbol: String, limit: Int): List<MarketNews> = emptyList()

    override fun fetchCategoryNews(category: NewsCategory, limit: Int): List<MarketNews> {
        if (!isEnabled()) {
            return emptyList()
        }
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        // Enrich only the items that survive the limit: each enrichment is a network fetch, so doing it
        // after `take` keeps the fetch count bounded by the requested limit rather than the full feed.
        return RssFeedRegistry.feedsFor(category)
            .flatMap { feed -> fetchFeed(feed, category) }
            .sortedByDescending { it.publishedAt }
            .take(safeLimit)
            .map { enrichContent(it) }
    }

    private fun fetchFeed(feed: RssFeedRegistry.Feed, category: NewsCategory): List<MarketNews> {
        val document = client.fetchFeed(feed.url) ?: return emptyList()
        return document.select("item").mapNotNull { item -> parseItem(item, feed, category) }
    }

    private fun parseItem(item: Element, feed: RssFeedRegistry.Feed, category: NewsCategory): MarketNews? {
        val title = item.selectFirst("title")?.text()?.trim().orEmpty()
        if (title.isEmpty()) {
            return null
        }
        val url = item.selectFirst("link")?.text()?.trim()?.ifEmpty { null }
            ?: item.selectFirst("guid")?.text()?.trim()?.ifEmpty { null }
            ?: return null
        val description = stripHtml(item.selectFirst("description")?.text().orEmpty())
        val content = description.ifEmpty { title }
        return MarketNews(
            id = identifierGenerator.nextId(),
            category = category,
            symbol = null,
            title = title,
            summary = summarize(content),
            content = content,
            source = "$SOURCE_NAME/${feed.publisher}",
            url = url,
            publishedAt = parsePublishedAt(item.selectFirst("pubDate")?.text()?.trim()),
        )
    }

    /**
     * Replaces the description-derived body with the full article fetched from [MarketNews.url], when
     * that fetch succeeds. A failed or empty fetch keeps the original (description) content, so a
     * paywalled or unreadable page degrades to the snippet instead of dropping the item. The summary
     * keeps its description origin so the list view stays short regardless of body length.
     */
    private fun enrichContent(news: MarketNews): MarketNews {
        val url = news.url ?: return news
        val fullContent = runCatching { client.fetchArticleContent(url) }
            .onFailure { e -> logger.debug("RSS article fetch failed for {}: {}", url, e.message) }
            .getOrNull()
        if (fullContent.isNullOrEmpty()) {
            return news
        }
        return news.copy(content = fullContent)
    }

    private fun stripHtml(html: String): String {
        if (html.isEmpty()) {
            return ""
        }
        return html
            .replace("<[^>]*>".toRegex(), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("\\s+".toRegex(), " ")
            .trim()
    }

    private fun summarize(content: String): String {
        return if (content.length <= SUMMARY_MAX_CHARS) {
            content
        } else {
            content.take(SUMMARY_MAX_CHARS).trimEnd() + "..."
        }
    }

    private fun parsePublishedAt(raw: String?): Instant {
        if (raw.isNullOrBlank()) {
            return Instant.now()
        }
        return runCatching { OffsetDateTime.parse(raw, RFC_1123).toInstant() }.getOrElse { Instant.now() }
    }

    private fun isEnabled(): Boolean {
        return configProvider[configKeys.overseasEnabled, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    companion object {
        private val logger = LoggerFactory.getLogger(RssNewsCollector::class.java)
        private const val SOURCE_NAME = "rss"
        private const val MAX_ITEMS = 100
        private const val SUMMARY_MAX_CHARS = 120
        private val RFC_1123: DateTimeFormatter =
            DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.ENGLISH)
    }
}
