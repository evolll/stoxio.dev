package com.lamprism.stoxio.market.news.collector.people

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
        val config = CHANNEL_MAP[category] ?: return emptyList()
        val html = client.fetchChannelPage(config.pageUrl, context)
        if (html.isNullOrEmpty()) {
            logger.warn("People.cn channel page empty for {}", category)
            unavailable()
        }
        val links = client.parseChannelLinks(html, config.pageUrl)
        val filtered = if (config.subdomainFilter != null) {
            links.filter { (url, _) -> url.contains(config.subdomainFilter) }
        } else {
            links
        }
        return filtered.take(limit).map { (url, title) -> buildArticle(url, title, category) }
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

    private fun parsePublishedAtFromUrl(url: String): Instant {
        return readPeopleDate(url)?.atStartOfDay()?.atOffset(ZoneOffset.ofHours(8))?.toInstant()
            ?: Instant.now()
    }

    private fun readPeopleDate(url: String): LocalDate? {
        val marker = "/n1/"
        val start = url.indexOf(marker)
        if (start < 0) {
            return null
        }
        val yearStart = start + marker.length
        val year = url.substringOrNull(yearStart, yearStart + YEAR_LENGTH)?.toIntOrNull() ?: return null
        val monthDayStart = url.indexOf('/', yearStart + YEAR_LENGTH).takeIf { it >= 0 }?.plus(1) ?: return null
        val monthDay = url.substringOrNull(monthDayStart, monthDayStart + MONTH_DAY_LENGTH) ?: return null
        val month = monthDay.substring(0, 2).toIntOrNull() ?: return null
        val day = monthDay.substring(2, 4).toIntOrNull() ?: return null
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    private fun String.substringOrNull(startIndex: Int, endIndex: Int): String? {
        if (startIndex < 0 || endIndex > length || startIndex >= endIndex) {
            return null
        }
        return substring(startIndex, endIndex)
    }

    private fun unavailable(): Nothing {
        throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE)
    }

    private data class ChannelConfig(
        val pageUrl: String,
        val subdomainFilter: String?,
    )

    companion object {
        private val logger = LoggerFactory.getLogger(PeopleNewsCollector::class.java)

        private val CHANNEL_MAP = mapOf(
            NewsCategory.GENERAL to ChannelConfig("http://finance.people.com.cn", null),
            NewsCategory.POLICY to ChannelConfig("http://www.people.com.cn", "politics.people.com.cn"),
            NewsCategory.INTERNATIONAL to ChannelConfig("http://www.people.com.cn", "world.people.com.cn"),
            NewsCategory.DOMESTIC to ChannelConfig("http://www.people.com.cn", "society.people.com.cn"),
        )

        private const val YEAR_LENGTH = 4
        private const val MONTH_DAY_LENGTH = 4
    }
}
