package com.lamprism.stoxio.market.news.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.market.news.NewsCategory
import java.time.Instant
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Component
import com.lamprism.stoxio.common.data.PageRequest as StoxioPageRequest
import org.springframework.data.domain.PageRequest as SpringPageRequest

/**
 * Access to the market_news table, including the recent-first lookups that back the read API.
 *
 * @author RollW
 */
@Component
class MarketNewsRepository(
    marketNewsDao: MarketNewsDao,
) : CommonRepository<MarketNewsEntity, Long>(marketNewsDao) {

    fun recentForResourceIds(
        newsResourceIds: Collection<String>,
        pageRequest: StoxioPageRequest,
    ): Page<MarketNewsEntity> {
        if (newsResourceIds.isEmpty()) {
            return Page(emptyList(), pageRequest.page, pageRequest.size, 0)
        }
        val springPage = findAll(
            { root, _, _ -> root.get(MarketNewsEntity_.resourceId).`in`(newsResourceIds) },
            springPageRequest(pageRequest),
        )
        return Page(springPage.content, springPage.number, springPage.size, springPage.totalElements)
    }

    fun recentByCategory(
        category: NewsCategory,
        pageRequest: StoxioPageRequest,
    ): Page<MarketNewsEntity> {
        val springPage = findAll(
            { root, _, cb -> cb.equal(root.get(MarketNewsEntity_.category), category) },
            springPageRequest(pageRequest),
        )
        return Page(springPage.content, springPage.number, springPage.size, springPage.totalElements)
    }

    /**
     * Returns the article with the given [url], or null when none is stored yet.
     */
    fun findByUrl(url: String): MarketNewsEntity? =
        findAll(
            { root, _, cb -> cb.equal(root.get(MarketNewsEntity_.urlHash), MarketNewsEntity.hashUrl(url)) },
            SpringPageRequest.of(0, 1),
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
                    cb.like(root.get(MarketNewsEntity_.TITLE), pattern),
                    cb.like(root.get(MarketNewsEntity_.SUMMARY), pattern),
                )
                val extra = extraPredicate?.toPredicate(root, query, cb)
                if (extra == null) keywordMatch else cb.and(keywordMatch, extra)
            },
            SpringPageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, MarketNewsEntity_.PUBLISHED_AT)),
        ).content
    }

    fun countSearchCandidates(
        keyword: String,
        extraPredicate: Specification<MarketNewsEntity>?,
    ): Long {
        val pattern = "%${keyword.lowercase()}%"
        return count { root, query, cb ->
            val keywordMatch = cb.or(
                cb.like(root.get(MarketNewsEntity_.TITLE), pattern),
                cb.like(root.get(MarketNewsEntity_.SUMMARY), pattern),
            )
            val extra = extraPredicate?.toPredicate(root, query, cb)
            if (extra == null) keywordMatch else cb.and(keywordMatch, extra)
        }
    }

    /**
     * Returns the total number of stored news items. Exposes the protected base count so the admin
     * overview can report it without reaching into persistence internals.
     */
    fun findAllPaged(pageRequest: SpringPageRequest): org.springframework.data.domain.Page<MarketNewsEntity> =
        findAll(
            SpringPageRequest.of(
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
            SpringPageRequest.of(0, 1),
        ).content.firstOrNull()
        return result?.publishedAt
    }

    fun oldestPublishedBefore(cutoff: Instant, limit: Int): List<MarketNewsEntity> {
        if (limit <= 0) {
            return emptyList()
        }
        return findAll(
            { root, _, cb -> cb.lessThan(root.get(MarketNewsEntity_.publishedAt), cutoff) },
            SpringPageRequest.of(
                0,
                limit,
                Sort.by(Sort.Direction.ASC, MarketNewsEntity_.PUBLISHED_AT),
            ),
        ).content
    }

    fun latestCreatedAtForResourceIds(newsResourceIds: Collection<String>): Instant? {
        if (newsResourceIds.isEmpty()) {
            return null
        }
        return findAll(
            { root, _, _ -> root.get(MarketNewsEntity_.resourceId).`in`(newsResourceIds) },
            SpringPageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, MarketNewsEntity_.CREATED_AT)),
        ).content.firstOrNull()?.createdAt
    }

    fun latestCreatedAtForCategory(category: NewsCategory): Instant? {
        return findAll(
            { root, _, cb -> cb.equal(root.get(MarketNewsEntity_.category), category) },
            SpringPageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, MarketNewsEntity_.CREATED_AT)),
        ).content.firstOrNull()?.createdAt
    }

    private fun springPageRequest(pageRequest: StoxioPageRequest): SpringPageRequest {
        return SpringPageRequest.of(
            pageRequest.page,
            pageRequest.size,
            Sort.by(Sort.Direction.DESC, MarketNewsEntity_.PUBLISHED_AT),
        )
    }
}
