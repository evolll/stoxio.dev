package com.lamprism.stoxio.market.news.collector.xinhua

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import com.lamprism.stoxio.market.news.NewsErrorCode
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Collects news from news.cn (Xinhua News Agency).
 *
 * Supports GENERAL, POLICY, and DOMESTIC categories by scraping the fortune and politics channel
 * index pages. Per-stock news is not supported.
 *
 * @author RollW
 */
@Service
class XinhuaNewsCollector(
    private val client: XinhuaNewsClient,
    private val identifierGenerator: IdentifierGenerator,
) : NewsCollector {

    override val sourceName: String get() = "xinhua"

    override fun supports(category: NewsCategory): Boolean =
        CHANNEL_MAP.containsKey(category)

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
        val channelUrl = CHANNEL_MAP[category] ?: return emptyList()
        val html = client.fetchChannelPage(channelUrl, context)
        if (html.isNullOrEmpty()) {
            logger.warn("Xinhua channel page empty for {}", category)
            unavailable()
        }
        val links = client.parseChannelLinks(html, channelUrl)
        return links.take(limit).map { (url, title) -> buildArticle(url, title, category) }
    }

    private fun buildArticle(url: String, title: String, category: NewsCategory): MarketNews {
        return MarketNews(
            id = identifierGenerator.nextId(),
            category = category,
            instrumentId = null,
            title = title,
            summary = title,
            content = title,
            source = sourceName,
            url = url,
            publishedAt = parsePublishedAtFromUrl(url),
        )
    }

    /**
     * Extracts a date from the Xinhua URL pattern: /fortune/20260612/xxx/c.html
     */
    private fun parsePublishedAtFromUrl(url: String): Instant {
        return readCompactDate(url)?.atStartOfDay()?.atOffset(ZoneOffset.ofHours(8))?.toInstant()
            ?: Instant.now()
    }

    private fun readCompactDate(url: String): LocalDate? {
        val parts = url.split('/')
        for (part in parts) {
            if (part.length != COMPACT_DATE_LENGTH || !part.all { it.isDigit() }) {
                continue
            }
            val year = part.substring(0, 4).toIntOrNull() ?: continue
            val month = part.substring(4, 6).toIntOrNull() ?: continue
            val day = part.substring(6, 8).toIntOrNull() ?: continue
            return runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: continue
        }
        return null
    }

    private fun unavailable(): Nothing {
        throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE)
    }

    companion object {
        private val logger = LoggerFactory.getLogger(XinhuaNewsCollector::class.java)

        private val CHANNEL_MAP = mapOf(
            NewsCategory.GENERAL to "https://www.news.cn/fortune/index.htm",
            NewsCategory.POLICY to "https://www.xinhuanet.com/politicspro/",
        )

        private const val COMPACT_DATE_LENGTH = 8
    }
}
