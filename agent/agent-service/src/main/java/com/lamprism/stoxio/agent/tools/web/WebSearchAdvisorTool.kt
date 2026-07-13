package com.lamprism.stoxio.agent.tools.web

import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import com.lamprism.stoxio.agent.tools.ToolArguments
import com.lamprism.stoxio.agent.tools.ToolCallResult
import com.lamprism.stoxio.agent.websearch.model.WebSearchFreshness
import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import com.lamprism.stoxio.agent.websearch.model.WebSearchResult
import com.lamprism.stoxio.agent.websearch.provider.WebSearchProvider
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import org.springframework.stereotype.Component

/**
 * Exposes external web search to the advisor.
 *
 * @author RollW
 */
@Component
class WebSearchAdvisorTool(
    private val provider: WebSearchProvider,
) : HeadlessAdvisorTool {

    @Tool(
        name = "web_search",
        value = [
            "Search the public web for current information not available from market, news, or macro tools. " +
                    "Use market and news tools first for Stoxio data. Returns title, URL, and summary without source-engine metadata. n is capped at 10.",
        ],
    )
    fun search(
        @P(name = "query", description = "Specific web search query") query: String,
        @P(name = "n", description = "Number of results to return, max 10") n: Int,
        @P(name = "freshness", description = "Optional recency filter: ANY, DAY, WEEK, MONTH, YEAR") freshness: String,
    ): ToolCallResult<List<WebSearchResult>> {
        val normalizedQuery = query.trim()
        if (normalizedQuery.isBlank()) {
            return ToolCallResult.fail("query is required and must not be blank.")
        }
        val parsedFreshness = WebSearchFreshness.parse(freshness)
            ?: return ToolCallResult.fail("Unknown freshness '$freshness'. Valid values: ANY, DAY, WEEK, MONTH, YEAR.")
        val results = provider.search(
            WebSearchRequest(normalizedQuery, ToolArguments.coerceLimit(n, MAX_RESULTS), parsedFreshness),
        )
        return if (results.isEmpty()) {
            ToolCallResult.fail("No web search result is currently available. Use other tools or retry later.")
        } else {
            ToolCallResult.ok(results)
        }
    }

    private companion object {
        private const val MAX_RESULTS = 10
    }
}
