package com.lamprism.stoxio.market.news

/**
 * Service provider interface for ranked free-text search over stored news.
 *
 * This is the seam that lets the relevance backend change without touching callers, mirroring the
 * HoldingProvider and ExchangeRateProvider conventions. The default implementation ranks portable
 * SQL LIKE candidates in memory; a future embedding or pgvector backed implementation can satisfy
 * the same contract by providing semantic ranking instead.
 *
 * @author RollW
 */
interface NewsSearchProvider {

    /**
     * Returns up to [limit] stored news items matching [keyword], best match first.
     *
     * @param keyword the free-text query matched against title and summary
     * @param filter optional narrowing constraints applied before ranking
     * @param limit the maximum number of items to return
     */
    fun search(keyword: String, filter: NewsSearchFilter, limit: Int): List<MarketNews>
}
