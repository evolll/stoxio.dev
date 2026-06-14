package com.lamprism.stoxio.market.news.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.stereotype.Component

/**
 * Access to the market_news_symbol join table that links articles to instrument symbols.
 *
 * @author RollW
 */
@Component
class MarketNewsSymbolRepository(
    marketNewsSymbolDao: MarketNewsSymbolDao,
) : CommonRepository<MarketNewsSymbolEntity, Long>(marketNewsSymbolDao) {

    fun symbolsFor(newsResourceId: String): Set<String> =
        findAll { root, _, cb ->
            cb.equal(root.get<String>(MarketNewsSymbolEntity_.NEWS_RESOURCE_ID), newsResourceId)
        }.mapTo(mutableSetOf()) { it.symbol }

    fun newsResourceIdsFor(symbol: String): List<String> =
        findAll { root, _, cb ->
            cb.equal(root.get<String>(MarketNewsSymbolEntity_.SYMBOL), symbol)
        }.map { it.newsResourceId }
}
