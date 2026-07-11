package com.lamprism.stoxio.agent.websearch

/**
 * Caches successful web search result sets.
 *
 * @author RollW
 */
interface WebSearchResultCache {

    fun find(request: WebSearchRequest): List<WebSearchResult>?

    fun put(request: WebSearchRequest, results: List<WebSearchResult>)
}
