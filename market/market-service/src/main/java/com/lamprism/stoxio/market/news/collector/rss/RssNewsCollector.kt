package com.lamprism.stoxio.market.news.collector.rss

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import com.lamprism.stoxio.market.news.NewsErrorCode
import com.lamprism.stoxio.market.news.collector.NewsSnippetCleaner
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Instant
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
 * publisher comes from the feed registration rather than a title suffix. This collector only builds
 * candidate items from feed metadata; the shared news pipeline fetches and cleans full article bodies
 * for the final selected items. The collector stands down when the overseas master switch is off; it
 * needs no API key.
 *
 * Parsing is defensive: an item without a title or link is skipped. If every configured feed for a
 * category is unreadable, the source reports an upstream failure so source health can fail over
 * cleanly; one bad feed does not abort the run when other feeds are readable.
 *
 * @author RollW
 */
@Service
class RssNewsCollector(
    private val client: RssNewsClient,
    private val identifierGenerator: IdentifierGenerator,
    private val configProvider: ConfigProvider,
) : NewsCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category in RssFeedRegistry.SUPPORTED_CATEGORIES && isEnabled()

    override fun fetchInstrumentNews(
        instrumentCode: String,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> = emptyList()

    override fun fetchCategoryNews(
        category: NewsCategory,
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
        val feeds = RssFeedRegistry.feedsFor(category)
        if (feeds.isEmpty()) {
            return emptyList()
        }
        val fetched = feeds.mapNotNull { feed -> fetchFeed(feed, category, context) }
        if (fetched.isEmpty()) {
            unavailable()
        }
        return fetched
            .flatten()
            .sortedByDescending { it.publishedAt }
            .take(safeLimit)
    }

    private fun fetchFeed(
        feed: RssFeedRegistry.Feed,
        category: NewsCategory,
        context: SourceRequestContext?,
    ): List<MarketNews>? {
        val document = client.fetchFeed(feed.url, context) ?: return null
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
        val description = NewsSnippetCleaner.clean(item.selectFirst("description")?.text().orEmpty())
        val content = description.ifEmpty { title }
        return MarketNews(
            id = identifierGenerator.nextId(),
            category = category,
            instrumentId = null,
            title = title,
            summary = content,
            content = content,
            source = "$SOURCE_NAME/${feed.publisher}",
            url = url,
            publishedAt = parsePublishedAt(item.selectFirst("pubDate")?.text()?.trim()),
        )
    }

    private fun parsePublishedAt(raw: String?): Instant {
        if (raw.isNullOrBlank()) {
            return Instant.now()
        }
        return runCatching { OffsetDateTime.parse(raw, RFC_1123).toInstant() }.getOrElse { Instant.now() }
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    private fun unavailable(): Nothing {
        throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val SOURCE_NAME = "rss"
        private const val MAX_ITEMS = 100
        private val RFC_1123: DateTimeFormatter =
            DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.ENGLISH)
    }
}
