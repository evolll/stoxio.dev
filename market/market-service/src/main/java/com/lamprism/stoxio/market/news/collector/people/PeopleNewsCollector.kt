package com.lamprism.stoxio.market.news.collector.people

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Collects news from people.com.cn (People's Daily Online).
 *
 * Supports GENERAL, POLICY, INTERNATIONAL, and DOMESTIC categories. The finance channel page is
 * scraped directly for GENERAL; for POLICY/INTERNATIONAL/DOMESTIC the main portal page is scraped
 * and articles are filtered by their subdomain (politics/world).
 *
 * @author RollW
 */
@Service
class PeopleNewsCollector(
    private val client: PeopleNewsClient,
    private val identifierGenerator: IdentifierGenerator,
) : NewsCollector {

    override val sourceName: String get() = "people"

    override fun supports(category: NewsCategory): Boolean =
        CHANNEL_MAP.containsKey(category)

    override fun fetchStockNews(symbol: String, limit: Int): List<MarketNews> = emptyList()

    override fun fetchCategoryNews(category: NewsCategory, limit: Int): List<MarketNews> {
        val config = CHANNEL_MAP[category] ?: return emptyList()
        val html = client.fetchChannelPage(config.pageUrl)
        if (html.isNullOrEmpty()) {
            logger.warn("People.cn channel page empty for {}", category)
            return emptyList()
        }
        val links = client.parseChannelLinks(html, config.pageUrl)
        val filtered = if (config.subdomainFilter != null) {
            links.filter { (url, _) -> url.contains(config.subdomainFilter) }
        } else {
            links
        }
        return filtered.take(limit).mapNotNull { (url, title) -> buildArticle(url, title, category) }
    }

    private fun buildArticle(url: String, title: String, category: NewsCategory): MarketNews? {
        val content = client.fetchArticleContent(url)
        if (content.isNullOrEmpty()) {
            logger.debug("People.cn article content empty for {}", url)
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

    private fun parsePublishedAtFromUrl(url: String): OffsetDateTime {
        val match = DATE_PATTERN.find(url)
        if (match != null) {
            val (year, monthDay) = match.destructured
            return runCatching {
                val dateStr = "$year-${monthDay.substring(0, 2)}-${monthDay.substring(2, 4)}"
                java.time.LocalDate.parse(dateStr).atStartOfDay().atOffset(ZoneOffset.ofHours(8))
            }.getOrElse { OffsetDateTime.now() }
        }
        return OffsetDateTime.now()
    }

    private data class ChannelConfig(
        val pageUrl: String,
        val subdomainFilter: String?,
    )

    companion object {
        private val logger = LoggerFactory.getLogger(PeopleNewsCollector::class.java)
        private const val SUMMARY_MAX_CHARS = 120

        private val CHANNEL_MAP = mapOf(
            NewsCategory.GENERAL to ChannelConfig("http://finance.people.com.cn", null),
            NewsCategory.POLICY to ChannelConfig("http://www.people.com.cn", "politics.people.com.cn"),
            NewsCategory.INTERNATIONAL to ChannelConfig("http://www.people.com.cn", "world.people.com.cn"),
            NewsCategory.DOMESTIC to ChannelConfig("http://www.people.com.cn", "society.people.com.cn"),
        )

        private val DATE_PATTERN = Regex("/n1/(\\d{4})/(\\d{4})/")
    }
}
