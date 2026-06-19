package com.lamprism.stoxio.market.news.collector.yahoo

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
 * Collects per-symbol overseas stock news from the Yahoo Finance headline RSS feed.
 *
 * Yahoo serves news only by ticker, so this collector supports the [NewsCategory.STOCK] category and
 * returns nothing for the broad category feeds. It is keyless and gated only by the overseas master
 * switch. Each RSS item already carries a usable description body, so the snippet is stored directly
 * without a follow-up article fetch.
 *
 * Parsing is defensive: an item without a title or link is skipped, and an unreadable feed yields an
 * empty list rather than an exception.
 *
 * @author RollW
 */
@Service
class YahooNewsCollector(
    private val client: YahooNewsClient,
    private val identifierGenerator: IdentifierGenerator,
    private val configProvider: ConfigProvider,
    private val configKeys: MarketSourceConfigKeys,
) : NewsCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category == NewsCategory.STOCK && isEnabled()

    override fun fetchStockNews(symbol: String, limit: Int): List<MarketNews> {
        if (!isEnabled()) {
            return emptyList()
        }
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val document = client.headlineFeed(symbol)
        if (document == null) {
            logger.warn("Yahoo news feed failed for symbol '{}'", symbol)
            return emptyList()
        }
        return document.select("item")
            .mapNotNull { item -> parseItem(item, symbol) }
            .take(safeLimit)
    }

    override fun fetchCategoryNews(category: NewsCategory, limit: Int): List<MarketNews> = emptyList()

    private fun parseItem(item: Element, symbol: String): MarketNews? {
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
            category = NewsCategory.STOCK,
            symbol = symbol,
            title = title,
            summary = summarize(content),
            content = content,
            source = SOURCE_NAME,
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
        private val logger = LoggerFactory.getLogger(YahooNewsCollector::class.java)
        private const val SOURCE_NAME = "yahoo"
        private const val MAX_ITEMS = 50
        private const val SUMMARY_MAX_CHARS = 120
        private val RFC_1123: DateTimeFormatter =
            DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.ENGLISH)
    }
}
