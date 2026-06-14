package com.lamprism.stoxio.market.news

/**
 * Read-side news API consumed by the REST layer and the agent tools.
 *
 * Reads come from persisted data rather than upstream sources so that callers stay fast and are
 * insulated from upstream outages; collection into storage is a separate concern.
 *
 * @author RollW
 */
interface MarketNewsQuery {

    /**
     * Returns a single news item by [id], or null if not found.
     */
    fun findById(id: String): MarketNews?

    /**
     * Returns up to [limit] most recent stored news items about [symbol], newest first.
     */
    fun recentForSymbol(symbol: String, limit: Int): List<MarketNews>

    /**
     * Returns up to [limit] most recent stored news items for [category], newest first.
     */
    fun recentByCategory(category: NewsCategory, limit: Int): List<MarketNews>

    /**
     * Returns up to [limit] stored news items matching [keyword] (case-insensitive, across title and
     * summary), ranked by relevance and recency. Delegates to the configured search provider.
     */
    fun searchNews(keyword: String, limit: Int): List<MarketNews>
}
