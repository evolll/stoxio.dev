package com.lamprism.stoxio.market.news.collector.sina

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import com.lamprism.stoxio.market.news.NewsErrorCode
import com.lamprism.stoxio.network.health.SourceRequestContext
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Collects market news from Sina Finance's public rolling news feed.
 *
 * The feed only returns a headline and short intro. This collector keeps that cheap candidate data;
 * the shared news pipeline fetches the article body for final selected items.
 *
 * @author RollW
 */
@Service
class SinaNewsCollector(
    private val client: SinaNewsClient,
    objectMapper: ObjectMapper,
    identifierGenerator: IdentifierGenerator,
) : NewsCollector {

    private val parser = SinaNewsParser(objectMapper, identifierGenerator)

    override val sourceName: String get() = SinaNewsParser.SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category in SUPPORTED_CATEGORIES

    override fun fetchInstrumentNews(
        instrumentCode: String,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> {
        val feed = fetch(NewsCategory.STOCK, limit, context)
        return feed.filter { it.title.contains(instrumentCode, ignoreCase = true) }.take(limit)
    }

    override fun fetchCategoryNews(
        category: NewsCategory,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> = fetch(category, limit, context)

    private fun fetch(category: NewsCategory, limit: Int, context: SourceRequestContext?): List<MarketNews> {
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val body = runCatching { client.fetchRoll(safeLimit, context) }
            .getOrElse { cause -> unavailable(cause) }
        if (body.isBlank()) {
            logger.warn("Sina news feed returned an empty response")
            unavailable()
        }
        return parser.parse(body, category).take(safeLimit)
    }

    private fun unavailable(): Nothing {
        throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE)
    }

    private fun unavailable(cause: Throwable): Nothing {
        throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE, cause)
    }

    companion object {
        private val logger = LoggerFactory.getLogger(SinaNewsCollector::class.java)
        private const val MAX_ITEMS = 100

        private val SUPPORTED_CATEGORIES = setOf(
            NewsCategory.GENERAL,
            NewsCategory.STOCK,
            NewsCategory.MARKET,
        )
    }
}
