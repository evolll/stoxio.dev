package com.lamprism.stoxio.market.news

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest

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
     * Returns stored news items about [instrumentId], newest first.
     */
    fun recentForInstrument(instrumentId: String, pageRequest: PageRequest): Page<MarketNews>

    /**
     * Returns stored news items for [category], newest first.
     */
    fun recentByCategory(category: NewsCategory, pageRequest: PageRequest): Page<MarketNews>

    /**
     * Returns stored news items matching [keyword] (case-insensitive, across title and
     * summary), ranked by relevance and recency. Delegates to the configured search provider.
     */
    fun searchNews(keyword: String, pageRequest: PageRequest): Page<MarketNews>
}
