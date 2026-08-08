package com.lamprism.stoxio.market.news.collector.yahoo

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
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Collects per-instrument overseas stock news from the Yahoo Finance headline RSS feed.
 *
 * Yahoo serves news only by ticker, so this collector supports the [NewsCategory.STOCK] category and
 * returns nothing for the broad category feeds. It is keyless and gated only by the overseas master
 * switch. The feed description is kept as a candidate snippet; the shared news pipeline fetches and
 * cleans full article bodies for final selected items.
 *
 * Parsing is defensive: an item without a title or link is skipped. An unreadable feed is reported
 * as an upstream failure so source health can fail over cleanly.
 *
 * @author RollW
 */
@Service
class YahooNewsCollector(
    private val client: YahooNewsClient,
    private val identifierGenerator: IdentifierGenerator,
    private val configProvider: ConfigProvider,
) : NewsCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category == NewsCategory.STOCK && isEnabled()

    override fun fetchInstrumentNews(
        instrumentCode: String,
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
        val document = client.headlineFeed(instrumentCode, context)
        if (document == null) {
            logger.warn("Yahoo news feed failed for instrument code '{}'", instrumentCode)
            unavailable()
        }
        return document.select("item")
            .mapNotNull { item -> parseItem(item, instrumentCode) }
            .take(safeLimit)
    }

    override fun fetchCategoryNews(
        category: NewsCategory,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> = emptyList()

    private fun parseItem(item: Element, instrumentCode: String): MarketNews? {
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
            category = NewsCategory.STOCK,
            instrumentId = instrumentCode,
            title = title,
            summary = content,
            content = content,
            source = SOURCE_NAME,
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
        private val logger = LoggerFactory.getLogger(YahooNewsCollector::class.java)
        private const val SOURCE_NAME = "yahoo"
        private const val MAX_ITEMS = 50
        private val RFC_1123: DateTimeFormatter =
            DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.ENGLISH)
    }
}
