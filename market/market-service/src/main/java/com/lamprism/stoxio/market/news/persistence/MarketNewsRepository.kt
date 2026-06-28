package com.lamprism.stoxio.market.news.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.news.NewsCategory
import java.time.Instant
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Component

/**
 * Access to the market_news table, including the recent-first lookups that back the read API.
 *
 * @author RollW
 */
@Component
class MarketNewsRepository(
    marketNewsDao: MarketNewsDao,
) : CommonRepository<MarketNewsEntity, Long>(marketNewsDao) {

    /**
     * Returns up to [limit] most recent articles linked to [symbol], newest first. The symbol
     * association lives in the market_news_symbol join table, so the link rows are resolved first and
     * the matching article rows are then loaded and ordered by publish time.
     */
    // TODO: fix here
    fun recentForSymbol(symbol: String, newsResourceIds: Collection<String>, limit: Int): List<MarketNewsEntity> {
        if (newsResourceIds.isEmpty()) {
            return emptyList()
        }
        return findAll(
            { root, _, _ -> root.get(MarketNewsEntity_.resourceId).`in`(newsResourceIds) },
            // Capping the result keeps the query bounded regardless of how much history is stored.
            PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, MarketNewsEntity_.PUBLISHED_AT)),
        ).content
    }

    /**
     * Returns up to [limit] most recent items for [category], newest first.
     */
    fun recentByCategory(category: NewsCategory, limit: Int): List<MarketNewsEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(MarketNewsEntity_.category), category) },
            // Capping the result keeps the query bounded regardless of how much history is stored.
            PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, MarketNewsEntity_.PUBLISHED_AT)),
        ).content

    /**
     * Returns the article with the given [url], or null when none is stored yet.
     */
    fun findByUrl(url: String): MarketNewsEntity? =
        findAll(
            { root, _, cb -> cb.equal(root.get(MarketNewsEntity_.urlHash), MarketNewsEntity.hashUrl(url)) },
            PageRequest.of(0, 1),
        ).content.firstOrNull()

    fun findByResourceId(resourceId: String): MarketNewsEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(MarketNewsEntity_.resourceId), resourceId)
        }.orElse(null)

    /**
     * Returns up to [limit] candidate articles matching [keyword] in title or summary, narrowed by
     * the optional [extraPredicate], newest first. Used by the search provider to gather a bounded
     * set of rows that it then ranks in memory; the SQL is intentionally portable (LOWER + LIKE only)
     * so it runs on any JPA database.
     */
    fun searchCandidates(
        keyword: String,
        extraPredicate: Specification<MarketNewsEntity>?,
        limit: Int,
    ): List<MarketNewsEntity> {
        val pattern = "%${keyword.lowercase()}%"
        return findAll(
            { root, query, cb ->
                val keywordMatch = cb.or(
                    cb.like(cb.lower(root.get(MarketNewsEntity_.TITLE)), pattern),
                    cb.like(cb.lower(root.get(MarketNewsEntity_.SUMMARY)), pattern),
                )
                val extra = extraPredicate?.toPredicate(root, query, cb)
                if (extra == null) keywordMatch else cb.and(keywordMatch, extra)
            },
            PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, MarketNewsEntity_.PUBLISHED_AT)),
        ).content
    }

    /**
     * Returns the total number of stored news items. Exposes the protected base count so the admin
     * overview can report it without reaching into persistence internals.
     */
    fun findAllPaged(pageRequest: PageRequest): org.springframework.data.domain.Page<MarketNewsEntity> =
        findAll(
            PageRequest.of(
                pageRequest.pageNumber,
                pageRequest.pageSize,
                Sort.by(Sort.Direction.DESC, MarketNewsEntity_.PUBLISHED_AT)
            )
        )

    /**
     * Returns the publish time of the newest stored item, or null when none is stored. Backs the
     * collection-freshness view in the admin API.
     */
    fun latestPublishedAt(): Instant? {
        val result = findAll(
            { root, query, cb ->
                query.orderBy(cb.desc(root.get(MarketNewsEntity_.publishedAt)))
                cb.conjunction()
            },
            PageRequest.of(0, 1),
        ).content.firstOrNull()
        return result?.publishedAt
    }
}
