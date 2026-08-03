package com.lamprism.stoxio.market.news.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.stereotype.Component

/**
 * Access to the join table that links articles to instruments.
 *
 * @author RollW
 */
@Component
class MarketNewsSymbolRepository(
    marketNewsSymbolDao: MarketNewsSymbolDao,
) : CommonRepository<MarketNewsSymbolEntity, Long>(marketNewsSymbolDao) {

    fun instrumentIdsFor(newsResourceId: String): Set<String> =
        findAll { root, _, cb ->
            cb.equal(root.get(MarketNewsSymbolEntity_.newsResourceId), newsResourceId)
        }.mapTo(mutableSetOf()) { it.instrumentId }

    fun newsResourceIdsForInstrument(instrumentId: String): List<String> =
        findAll { root, _, cb ->
            cb.equal(root.get(MarketNewsSymbolEntity_.instrumentId), instrumentId)
        }.map { it.newsResourceId }

    fun newsResourceIdsForInstruments(instrumentIds: Collection<String>): List<String> {
        val ids = instrumentIds.distinct()
        if (ids.isEmpty()) {
            return emptyList()
        }
        return findAll { root, _, _ ->
            root.get<String>(MarketNewsSymbolEntity_.instrumentId).`in`(ids)
        }.map { link -> link.newsResourceId }.distinct()
    }

    fun deleteByNewsResourceIds(newsResourceIds: Collection<String>) {
        if (newsResourceIds.isEmpty()) {
            return
        }
        val links = findAll { root, _, _ ->
            root.get(MarketNewsSymbolEntity_.newsResourceId).`in`(newsResourceIds)
        }
        deleteAll(links)
    }
}
