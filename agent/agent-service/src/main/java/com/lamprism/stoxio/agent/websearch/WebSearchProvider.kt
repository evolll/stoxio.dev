package com.lamprism.stoxio.agent.websearch

/**
 * Provides public web search results for advisor tools.
 *
 * @author RollW
 */
interface WebSearchProvider {

    fun search(request: WebSearchRequest): List<WebSearchResult>
}
