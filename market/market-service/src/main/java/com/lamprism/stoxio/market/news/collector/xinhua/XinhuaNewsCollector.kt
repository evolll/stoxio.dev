package com.lamprism.stoxio.market.news.collector.xinhua

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import java.time.OffsetDateTime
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

    override fun fetchStockNews(symbol: String, limit: Int): List<MarketNews> = emptyList()

    override fun fetchCategoryNews(category: NewsCategory, limit: Int): List<MarketNews> {
        val channelUrl = CHANNEL_MAP[category] ?: return emptyList()
        val html = client.fetchChannelPage(channelUrl)
        if (html.isNullOrEmpty()) {
            logger.warn("Xinhua channel page empty for {}", category)
            return emptyList()
        }
        val links = client.parseChannelLinks(html, channelUrl)
        return links.take(limit).mapNotNull { (url, title) -> buildArticle(url, title, category) }
    }

    private fun buildArticle(url: String, title: String, category: NewsCategory): MarketNews? {
        val content = client.fetchArticleContent(url)
        if (content.isNullOrEmpty()) {
            logger.debug("Xinhua article content empty for {}", url)
            return null
        }
        return MarketNews(
            id = identifierGenerator.nextId(),
            category = category,
            symbol = null,
            title = title,
            summary = summarize(content),
            content = content,
            source = sourceName,
            url = url,
            publishedAt = parsePublishedAtFromUrl(url),
        )
    }

    private fun summarize(content: String): String {
        val first = content.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: content.trim()
        return if (first.length <= SUMMARY_MAX_CHARS) first
        else first.take(SUMMARY_MAX_CHARS).trimEnd() + "..."
    }

    /**
     * Extracts a date from the Xinhua URL pattern: /fortune/20260612/xxx/c.html
     */
    private fun parsePublishedAtFromUrl(url: String): OffsetDateTime {
        val match = DATE_PATTERN.find(url)
        if (match != null) {
            val dateStr = match.groupValues[1]
            return runCatching {
                val year = dateStr.substring(0, 4).toInt()
                val month = dateStr.substring(4, 6).toInt()
                val day = dateStr.substring(6, 8).toInt()
                java.time.LocalDate.of(year, month, day).atStartOfDay().atOffset(ZoneOffset.ofHours(8))
            }.getOrElse { OffsetDateTime.now() }
        }
        return OffsetDateTime.now()
    }

    companion object {
        private val logger = LoggerFactory.getLogger(XinhuaNewsCollector::class.java)
        private const val SUMMARY_MAX_CHARS = 120

        private val CHANNEL_MAP = mapOf(
            NewsCategory.GENERAL to "https://www.news.cn/fortune/index.htm",
            NewsCategory.POLICY to "https://www.xinhuanet.com/politicspro/",
        )

        private val DATE_PATTERN = Regex("/(\\d{8})/")
    }
}
