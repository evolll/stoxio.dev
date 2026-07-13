package com.lamprism.stoxio.agent.websearch.cache

import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import com.lamprism.stoxio.agent.websearch.model.WebSearchResult

/**
 * Caches successful web search result sets.
 *
 * @author RollW
 */
interface WebSearchResultCache {

    fun find(request: WebSearchRequest): List<WebSearchResult>?

    fun put(request: WebSearchRequest, results: List<WebSearchResult>)
}
