package com.lamprism.stoxio.market.news.search

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsSearchFilter
import com.lamprism.stoxio.market.news.NewsSearchProvider
import com.lamprism.stoxio.market.news.persistence.MarketNewsEntity
import com.lamprism.stoxio.market.news.persistence.MarketNewsEntity_
import com.lamprism.stoxio.market.news.persistence.MarketNewsRepository
import com.lamprism.stoxio.market.news.persistence.MarketNewsSymbolRepository
import com.lamprism.stoxio.market.news.processor.NewsTextNormalizer
import jakarta.persistence.criteria.Predicate
import java.time.Duration
import java.time.OffsetDateTime
import java.util.Locale
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Component

/**
 * Default, database-portable news search backed by JPA.
 *
 * Candidates are gathered with portable SQL (LOWER + LIKE on title and summary plus any filter
 * predicates) so the query runs unchanged on any JPA database, including H2; ranking is then done in
 * memory by a simple relevance score (a title hit outweighs a summary hit, with light term-frequency)
 * combined with a recency decay, after which the list is truncated to the requested limit. Pulling a
 * bounded candidate set and ranking in Kotlin keeps the SQL trivial and the relevance logic testable
 * without any database-specific full-text or vector features.
 *
 * This is the *Provider seam (mirroring HoldingLotProvider and ExchangeRateProvider): a future
 * PgVectorNewsSearchProvider or EmbeddingNewsSearchProvider can implement [NewsSearchProvider] with
 * semantic ranking and replace this without touching callers.
 *
 * @author RollW
 */
@Component
class JpaNewsSearchProvider(
    private val marketNewsRepository: MarketNewsRepository,
    private val marketNewsSymbolRepository: MarketNewsSymbolRepository,
) : NewsSearchProvider {

    override fun search(keyword: String, filter: NewsSearchFilter, pageRequest: PageRequest): Page<MarketNews> {
        if (keyword.isBlank()) {
            return Page(emptyList(), pageRequest.page, pageRequest.size, 0)
        }
        val normalizedKeyword = keyword.trim()
        val candidateLimit = candidateLimit(pageRequest)
        val candidates = marketNewsRepository.searchCandidates(
            keyword = normalizedKeyword,
            extraPredicate = filterSpecification(filter),
            limit = candidateLimit,
        )
        val terms = splitTerms(normalizedKeyword.lowercase(Locale.ROOT))
        val now = OffsetDateTime.now()
        val ranked = candidates
            .map { entity -> entity to score(entity, terms, now) }
            .sortedByDescending { it.second }
            .map { it.first.toMarketNews(filter.instrumentId) }
        return Page(
            content = pageSlice(ranked, pageRequest),
            page = pageRequest.page,
            size = pageRequest.size,
            total = ranked.size.toLong(),
        )
    }

    /**
     * Builds the optional non-keyword predicate from [filter], or null when nothing is constrained.
     * An instrument filter is resolved through the join table to a set of article ids so the predicate
     * stays a portable IN clause rather than a JPQL join.
     */
    private fun filterSpecification(filter: NewsSearchFilter): Specification<MarketNewsEntity>? {
        val instrumentNewsIds = filter.instrumentId?.let {
            marketNewsSymbolRepository.newsResourceIdsForInstrument(it)
        }
        if (instrumentNewsIds != null && instrumentNewsIds.isEmpty()) {
            // The instrument matches no stored article, so the search can never return a row; an
            // always-false predicate short-circuits the candidate query.
            return Specification { _, _, cb -> cb.disjunction() }
        }
        val hasFilter = filter.category != null ||
                filter.source != null ||
                filter.fromTime != null ||
                filter.toTime != null ||
                instrumentNewsIds != null
        if (!hasFilter) {
            return null
        }
        return Specification { root, _, cb ->
            val predicates = mutableListOf<Predicate>()
            instrumentNewsIds?.let { predicates += root.get<String>(MarketNewsEntity_.RESOURCE_ID).`in`(it) }
            filter.category?.let {
                predicates += cb.equal(root.get<NewsCategory>(MarketNewsEntity_.CATEGORY), it)
            }
            filter.source?.let {
                predicates += cb.equal(cb.lower(root.get(MarketNewsEntity_.SOURCE)), it.lowercase(Locale.ROOT))
            }
            filter.fromTime?.let {
                predicates += cb.greaterThanOrEqualTo(root.get(MarketNewsEntity_.PUBLISHED_AT), it)
            }
            filter.toTime?.let {
                predicates += cb.lessThanOrEqualTo(root.get(MarketNewsEntity_.PUBLISHED_AT), it)
            }
            cb.and(*predicates.toTypedArray())
        }
    }

    /**
     * Scores one candidate against the query [terms] with a title-weighted term match plus a recency
     * decay, so a strong but old hit can still be outranked by a fresher, comparably strong one.
     */
    private fun score(entity: MarketNewsEntity, terms: List<String>, now: OffsetDateTime): Double {
        val title = entity.title.lowercase(Locale.ROOT)
        val summary = entity.summary.lowercase(Locale.ROOT)
        var relevance = 0.0
        for (term in terms) {
            relevance += occurrences(title, term) * TITLE_WEIGHT
            relevance += occurrences(summary, term) * SUMMARY_WEIGHT
        }
        val ageHours = Duration.between(entity.publishedAt, now).toHours().coerceAtLeast(0).toDouble()
        val recency = HALF_LIFE_HOURS / (HALF_LIFE_HOURS + ageHours)
        return relevance * (1.0 + recency)
    }

    private fun occurrences(haystack: String, term: String): Int {
        if (term.isEmpty()) {
            return 0
        }
        var count = 0
        var index = haystack.indexOf(term)
        while (index >= 0) {
            count++
            index = haystack.indexOf(term, index + term.length)
        }
        return count
    }

    private fun splitTerms(text: String): List<String> {
        val terms = mutableListOf<String>()
        val current = StringBuilder()
        for (char in text) {
            if (char.isWhitespace() || char == '\u3000') {
                flushTerm(terms, current)
            } else {
                current.append(char)
            }
        }
        flushTerm(terms, current)
        return terms.map { term -> NewsTextNormalizer.collapseWhitespace(term).trim() }
            .filter { term -> term.isNotEmpty() }
    }

    private fun flushTerm(terms: MutableList<String>, current: StringBuilder) {
        if (current.isEmpty()) {
            return
        }
        terms.add(current.toString())
        current.clear()
    }

    private fun candidateLimit(pageRequest: PageRequest): Int {
        val required = pageRequest.offset() + pageRequest.size
        return required.coerceAtLeast(DEFAULT_CANDIDATE_LIMIT.toLong())
            .coerceAtMost(MAX_CANDIDATE_LIMIT.toLong())
            .toInt()
    }

    private fun pageSlice(items: List<MarketNews>, pageRequest: PageRequest): List<MarketNews> {
        val start = pageRequest.offset()
        if (start >= items.size) {
            return emptyList()
        }
        val from = start.toInt()
        val to = (start + pageRequest.size).coerceAtMost(items.size.toLong()).toInt()
        return items.subList(from, to)
    }

    companion object {
        private const val DEFAULT_CANDIDATE_LIMIT = 200
        private const val MAX_CANDIDATE_LIMIT = 1000
        private const val TITLE_WEIGHT = 3.0
        private const val SUMMARY_WEIGHT = 1.0
        private const val HALF_LIFE_HOURS = 48.0
    }
}
