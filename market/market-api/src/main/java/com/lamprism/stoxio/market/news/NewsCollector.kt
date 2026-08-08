package com.lamprism.stoxio.market.news

import com.lamprism.stoxio.network.health.SourceRequestContext

/**
 * Service provider interface for fetching market news from an upstream source.
 *
 * This is the seam that isolates the AKShare-to-Java rewrite of the news endpoints: each
 * implementation talks to one concrete upstream for one or more categories. The rest of the system
 * depends only on this interface, so adding or replacing a source never touches callers.
 *
 * @author RollW
 */
interface NewsCollector {

    /**
     * Whether this collector can serve the given [category].
     */
    fun supports(category: NewsCategory): Boolean

    /**
     * Fetches up to [limit] most recent news items about the instrument [instrumentCode], newest
     * first.
     */
    fun fetchInstrumentNews(
        instrumentCode: String,
        limit: Int,
        context: SourceRequestContext? = null,
    ): List<MarketNews>

    /**
     * Fetches up to [limit] most recent news items for [category], newest first.
     */
    fun fetchCategoryNews(
        category: NewsCategory,
        limit: Int,
        context: SourceRequestContext? = null,
    ): List<MarketNews>

    /**
     * Stable name of the upstream source, used for logging and diagnostics.
     */
    val sourceName: String
}
