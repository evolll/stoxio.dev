package com.lamprism.stoxio.agent.websearch.cache

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.agent.websearch.model.WebSearchFreshness
import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import com.lamprism.stoxio.agent.websearch.model.WebSearchResult
import java.time.Duration
import org.springframework.stereotype.Component

/**
 * Stores successful result sets with a freshness-aware lifetime.
 *
 * @author RollW
 */
@Component
class WebSearchResultCacheImpl : WebSearchResultCache {
    private val generalResults: Cache<WebSearchRequest, List<WebSearchResult>> = Caffeine.newBuilder()
        .maximumSize(GENERAL_CACHE_SIZE)
        .expireAfterWrite(GENERAL_CACHE_TTL)
        .build()
    private val freshResults: Cache<WebSearchRequest, List<WebSearchResult>> = Caffeine.newBuilder()
        .maximumSize(FRESH_CACHE_SIZE)
        .expireAfterWrite(FRESH_CACHE_TTL)
        .build()

    override fun find(request: WebSearchRequest): List<WebSearchResult>? =
        cacheFor(request).getIfPresent(request)?.toList()

    override fun put(request: WebSearchRequest, results: List<WebSearchResult>) {
        if (results.isNotEmpty()) {
            cacheFor(request).put(request, results.toList())
        }
    }

    private fun cacheFor(request: WebSearchRequest): Cache<WebSearchRequest, List<WebSearchResult>> =
        if (request.freshness == WebSearchFreshness.ANY) generalResults else freshResults

    private companion object {
        private const val GENERAL_CACHE_SIZE = 1_000L
        private const val FRESH_CACHE_SIZE = 500L
        private val GENERAL_CACHE_TTL = Duration.ofMinutes(10)
        private val FRESH_CACHE_TTL = Duration.ofMinutes(2)
    }
}
