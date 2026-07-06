package com.lamprism.stoxio.market.news

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest

/**
 * Service provider interface for ranked free-text search over stored news.
 *
 * This is the seam that lets the relevance backend change without touching callers, mirroring the
 * HoldingLotProvider and ExchangeRateProvider conventions. The default implementation ranks portable
 * SQL LIKE candidates in memory; a future embedding or pgvector backed implementation can satisfy
 * the same contract by providing semantic ranking instead.
 *
 * @author RollW
 */
interface NewsSearchProvider {

    /**
     * Returns stored news items matching [keyword], best match first.
     *
     * @param keyword the free-text query matched against title and summary
     * @param filter optional narrowing constraints applied before ranking
     * @param pageRequest zero-indexed pagination
     */
    fun search(keyword: String, filter: NewsSearchFilter, pageRequest: PageRequest): Page<MarketNews>
}
