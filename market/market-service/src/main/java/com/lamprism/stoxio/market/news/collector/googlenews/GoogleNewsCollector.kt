package com.lamprism.stoxio.market.news.collector.googlenews

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import com.lamprism.stoxio.market.news.NewsErrorCode
import com.lamprism.stoxio.network.health.SourceRequestContext
import org.springframework.stereotype.Service

/**
 * Collects overseas news from the Google News RSS feed.
 *
 * Google News is keyless and broad: a free-text query covers per-instrument news by ticker and each
 * category maps to a curated English query. Broad financial outlets the platform does not scrape
 * directly, including Bloomberg and Reuters, are reached here through their public reporting that
 * Google indexes, so there is no need to fight those sites' WAFs for a direct integration.
 *
 * The RSS feed yields only a headline and a short snippet. This collector keeps that cheap feed
 * parsing separate from article body extraction; the shared news pipeline fetches full bodies only
 * after deduplication and final limiting.
 *
 * @author RollW
 */
@Service
class GoogleNewsCollector(
    private val client: GoogleNewsClient,
    identifierGenerator: IdentifierGenerator,
    private val configProvider: ConfigProvider,
) : NewsCollector {

    private val parser = GoogleNewsParser(identifierGenerator)

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category in SUPPORTED_CATEGORIES && isEnabled()

    override fun fetchInstrumentNews(
        instrumentCode: String,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> {
        return fetch("$instrumentCode stock", NewsCategory.STOCK, instrumentCode, limit, context)
    }

    override fun fetchCategoryNews(
        category: NewsCategory,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> {
        return fetch(queryFor(category), category, null, limit, context)
    }

    private fun fetch(
        query: String,
        category: NewsCategory,
        symbol: String?,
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
        val document = client.searchFeed(query, context) ?: unavailable()
        return parser.parse(document, category, symbol).take(safeLimit)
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
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    private fun unavailable(): Nothing {
        throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE)
    }

    companion object {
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
