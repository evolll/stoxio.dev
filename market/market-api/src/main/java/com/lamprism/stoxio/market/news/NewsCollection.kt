package com.lamprism.stoxio.market.news

/**
 * Live news collection that fetches from upstream sources AND stores what it fetched in one step.
 *
 * This is the single path for on-demand collection. Reads ([MarketNewsQuery]) serve already-stored
 * data; when a caller needs fresh data not yet in storage it collects through this seam, and the
 * fetched items — including any article bodies pulled during the fetch — are persisted as part of
 * the same call rather than by a separate follow-up step. Persistence is idempotent by URL, so
 * collecting the same items twice never duplicates rows.
 *
 * @author RollW
 */
interface NewsCollection {

    /**
     * Fetches up to [limit] recent news items about [instrumentId] from upstream, stores
     * them, and returns them newest first.
     */
    fun collectInstrument(instrumentId: String, limit: Int): List<MarketNews>

    /**
     * Fetches up to [limit] recent news items for [category] from upstream, stores them, and returns
     * them newest first.
     */
    fun collectCategory(category: NewsCategory, limit: Int): List<MarketNews>
}
