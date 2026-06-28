package com.lamprism.stoxio.market.news.collector.sina

import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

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
    private val parser: SinaNewsParser,
) : NewsCollector {

    override val sourceName: String get() = SinaNewsParser.SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category in SUPPORTED_CATEGORIES

    override fun fetchStockNews(symbol: String, limit: Int): List<MarketNews> {
        val feed = fetch(NewsCategory.STOCK, limit)
        return feed.filter { it.title.contains(symbol, ignoreCase = true) }.take(limit)
    }

    override fun fetchCategoryNews(category: NewsCategory, limit: Int): List<MarketNews> =
        fetch(category, limit)

    private fun fetch(category: NewsCategory, limit: Int): List<MarketNews> {
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val body = runCatching { client.fetchRoll(safeLimit) }
            .onFailure { e -> logger.warn("Sina news feed failed: {}", e.message) }
            .getOrNull() ?: return emptyList()
        return parser.parse(body, category).take(safeLimit)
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
