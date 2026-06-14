package com.lamprism.stoxio.market.news.collector.googlenews

import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.collector.MarketSourceConfigKeys
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Collects overseas news from the Google News RSS feed.
 *
 * Google News is keyless and broad: a free-text query covers per-symbol news (the ticker) and each
 * category maps to a curated English query. Broad financial outlets the platform does not scrape
 * directly, including Bloomberg and Reuters, are reached here through their public reporting that
 * Google indexes, so there is no need to fight those sites' WAFs for a direct integration.
 *
 * The RSS feed yields only a headline and a short snippet, so for each item the full article body is
 * fetched from the linked page; when that fetch yields nothing the snippet is kept as the body. The
 * collector stands down when the overseas master switch is off.
 *
 * @author RollW
 */
@Service
class GoogleNewsCollector(
    private val client: GoogleNewsClient,
    private val parser: GoogleNewsParser,
    private val configProvider: ConfigProvider,
    private val configKeys: MarketSourceConfigKeys,
) : NewsCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category in SUPPORTED_CATEGORIES && isEnabled()

    override fun fetchStockNews(symbol: String, limit: Int): List<MarketNews> {
        return fetch("$symbol stock", NewsCategory.STOCK, symbol, limit)
    }

    override fun fetchCategoryNews(category: NewsCategory, limit: Int): List<MarketNews> {
        return fetch(queryFor(category), category, null, limit)
    }

    private fun fetch(query: String, category: NewsCategory, symbol: String?, limit: Int): List<MarketNews> {
        if (!isEnabled()) {
            return emptyList()
        }
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val document = client.searchFeed(query)
        if (document == null) {
            logger.warn("Google News feed failed for query '{}'", query)
            return emptyList()
        }
        return parser.parse(document, category, symbol).take(safeLimit).map { enrichContent(it) }
    }

    private fun enrichContent(news: MarketNews): MarketNews {
        val url = news.url ?: return news
        val fullContent = runCatching { client.fetchArticleContent(url) }
            .onFailure { e -> logger.debug("Google News article fetch failed for {}: {}", url, e.message) }
            .getOrNull()
        if (fullContent.isNullOrEmpty()) {
            return news
        }
        return news.copy(content = fullContent)
    }

    /**
     * Maps a category to the English query that surfaces that kind of news from Google. The routing
     * lives here so a future term tweak stays local to this collector.
     */
    private fun queryFor(category: NewsCategory): String = when (category) {
        NewsCategory.GENERAL -> "financial markets"
        NewsCategory.MARKET -> "stock market"
        NewsCategory.INTERNATIONAL -> "global economy markets"
        NewsCategory.POLICY -> "central bank monetary policy"
        else -> "financial markets"
    }

    private fun isEnabled(): Boolean {
        return configProvider[configKeys.overseasEnabled, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    companion object {
        private val logger = LoggerFactory.getLogger(GoogleNewsCollector::class.java)
        private const val SOURCE_NAME = "googlenews"
        private const val MAX_ITEMS = 100

        private val SUPPORTED_CATEGORIES = setOf(
            NewsCategory.GENERAL,
            NewsCategory.MARKET,
            NewsCategory.STOCK,
            NewsCategory.INTERNATIONAL,
            NewsCategory.POLICY,
        )
    }
}
