package com.lamprism.stoxio.market.news.collector.rss

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.collector.MarketSourceConfigKeys
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.jsoup.nodes.Element
import org.springframework.stereotype.Service

/**
 * Collects market news from the major financial outlets' public RSS feeds (CNBC, MarketWatch,
 * Nasdaq) listed in [RssFeedRegistry].
 *
 * These are single-publisher feeds (unlike Google News), so the headline is stored verbatim and the
 * publisher comes from the feed registration rather than a title suffix. Each `<item>` already
 * carries a description usable as the body, so there is no follow-up article fetch. The collector
 * stands down when the overseas master switch is off; it needs no API key.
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
        return RssFeedRegistry.feedsFor(category)
            .flatMap { feed -> fetchFeed(feed, category) }
            .sortedByDescending { it.publishedAt }
            .take(safeLimit)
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

    private fun parsePublishedAt(raw: String?): OffsetDateTime {
        if (raw.isNullOrBlank()) {
            return OffsetDateTime.now()
        }
        return runCatching { OffsetDateTime.parse(raw, RFC_1123) }.getOrElse { OffsetDateTime.now() }
    }

    private fun isEnabled(): Boolean {
        return configProvider[configKeys.overseasEnabled, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    companion object {
        private const val SOURCE_NAME = "rss"
        private const val MAX_ITEMS = 100
        private const val SUMMARY_MAX_CHARS = 120
        private val RFC_1123: DateTimeFormatter =
            DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.ENGLISH)
    }
}
