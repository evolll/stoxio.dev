package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.market.news.MarketNews

/**
 * Ranks collected articles by likely usefulness before storage limits are applied.
 *
 * @author RollW
 */
interface NewsArticleRanker {
    fun best(items: List<MarketNews>, limit: Int): List<MarketNews>

    fun newestFirst(items: List<MarketNews>): List<MarketNews>

    fun score(item: MarketNews): Int
}
