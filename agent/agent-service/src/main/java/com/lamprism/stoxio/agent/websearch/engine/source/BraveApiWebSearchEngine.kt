package com.lamprism.stoxio.agent.websearch.engine.source

import com.lamprism.stoxio.agent.config.WebSearchConfigKeys
import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngine
import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngineResult
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpRequest
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpResponse
import com.lamprism.stoxio.agent.websearch.model.WebSearchFreshness
import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import com.lamprism.stoxio.config.ConfigProvider
import org.jsoup.parser.Parser
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Component
import org.springframework.web.util.UriComponentsBuilder
import tools.jackson.databind.ObjectMapper

/**
 * Searches Brave through its configured official API.
 *
 * @author RollW
 */
@Component
class BraveApiWebSearchEngine(
    private val configProvider: ConfigProvider,
    private val objectMapper: ObjectMapper,
) : WebSearchEngine {
    override val id: String = "brave-api"
    override val qualityWeight: Int = 90

    override fun supports(request: WebSearchRequest): Boolean = apiKey().isNotBlank()

    override fun createRequest(request: WebSearchRequest): WebSearchHttpRequest = WebSearchHttpRequest(
        HttpMethod.GET,
        UriComponentsBuilder.fromUriString(SEARCH_URL)
            .queryParam("q", request.query)
            .queryParam("count", request.limit)
            .queryParam("text_decorations", false)
            .apply { freshnessValue(request.freshness)?.let { value -> queryParam("time_range", value) } }
            .build()
            .encode()
            .toUri(),
        headers = mapOf(SUBSCRIPTION_TOKEN_HEADER to apiKey()),
    )

    override fun parse(response: WebSearchHttpResponse): List<WebSearchEngineResult> {
        val payload = objectMapper.readTree(response.body)
        return payload.path("web").path("results").mapNotNull { entry ->
            WebSearchEngineResult(
                Parser.unescapeEntities(entry.path("title").asString(), false).trim(),
                entry.path("url").asString().trim(),
                Parser.unescapeEntities(entry.path("description").asString(), false).trim(),
            ).takeIf { result -> result.title.isNotBlank() && result.url.isNotBlank() }
        }
    }

    private fun apiKey(): String =
        configProvider[WebSearchConfigKeys.BRAVE_API_KEY, WebSearchConfigKeys.DEFAULT_BLANK].trim()

    private fun freshnessValue(freshness: WebSearchFreshness): String? = when (freshness) {
        WebSearchFreshness.ANY -> null
        WebSearchFreshness.DAY -> "past_day"
        WebSearchFreshness.WEEK -> "past_week"
        WebSearchFreshness.MONTH -> "past_month"
        WebSearchFreshness.YEAR -> "past_year"
    }

    private companion object {
        private const val SEARCH_URL = "https://api.search.brave.com/res/v1/web/search"
        private const val SUBSCRIPTION_TOKEN_HEADER = "X-Subscription-Token"
    }
}
