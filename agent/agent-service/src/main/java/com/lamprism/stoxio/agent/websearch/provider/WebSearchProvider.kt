package com.lamprism.stoxio.agent.websearch.provider

import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import com.lamprism.stoxio.agent.websearch.model.WebSearchResult

/**
 * Provides public web search results for advisor tools.
 *
 * @author RollW
 */
interface WebSearchProvider {

    fun search(request: WebSearchRequest): List<WebSearchResult>
}
