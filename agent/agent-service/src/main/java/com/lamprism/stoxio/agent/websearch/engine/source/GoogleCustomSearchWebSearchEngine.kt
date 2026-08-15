package com.lamprism.stoxio.agent.websearch.engine.source

import com.lamprism.stoxio.agent.config.WebSearchConfigKeys
import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngine
import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngineResult
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpRequest
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpResponse
import com.lamprism.stoxio.agent.websearch.model.WebSearchFreshness
import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.network.http.SourceHttpException
import com.lamprism.stoxio.network.throttle.SourceRequestBudget
import java.time.Duration
import org.jsoup.parser.Parser
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Component
import org.springframework.web.util.UriComponentsBuilder
import tools.jackson.databind.ObjectMapper

/**
 * Searches Google through a configured Programmable Search Engine.
 *
 * @author RollW
 */
@Component
class GoogleCustomSearchWebSearchEngine(
    private val configProvider: ConfigProvider,
    private val objectMapper: ObjectMapper,
    private val requestBudget: SourceRequestBudget,
) : WebSearchEngine {
    override val id: String = "google-custom-search"
    override val qualityWeight: Int = 100
    override val minimumRequestInterval: Duration = Duration.ofSeconds(2)

    override fun supports(request: WebSearchRequest): Boolean = apiKey().isNotBlank() && searchEngineId().isNotBlank()

    override fun createRequest(request: WebSearchRequest): WebSearchHttpRequest {
        if (!requestBudget.tryAcquire(DAY_BUDGET_KEY, Duration.ofDays(1), DAY_LIMIT)) {
            throw SourceHttpException(429, "Google CSE local request budget exhausted.", Duration.ofHours(1))
        }
        return WebSearchHttpRequest(
        HttpMethod.GET,
        UriComponentsBuilder.fromUriString(SEARCH_URL)
            .queryParam("q", request.query)
            .queryParam("key", apiKey())
            .queryParam("cx", searchEngineId())
            .queryParam("num", request.limit)
            .apply { freshnessValue(request.freshness)?.let { value -> queryParam("dateRestrict", value) } }
            .build()
            .encode()
            .toUri(),
        )
    }

    override fun parse(response: WebSearchHttpResponse): List<WebSearchEngineResult> {
        val payload = objectMapper.readTree(response.body)
        return payload.path("items").mapNotNull { entry ->
            WebSearchEngineResult(
                Parser.unescapeEntities(entry.path("title").asString(), false).trim(),
                entry.path("link").asString().trim(),
                Parser.unescapeEntities(entry.path("snippet").asString(), false).trim(),
            ).takeIf { result -> result.title.isNotBlank() && result.url.isNotBlank() }
        }
    }

    private fun apiKey(): String =
        configProvider[WebSearchConfigKeys.GOOGLE_API_KEY, WebSearchConfigKeys.DEFAULT_BLANK].trim()

    private fun searchEngineId(): String =
        configProvider[WebSearchConfigKeys.GOOGLE_SEARCH_ENGINE_ID, WebSearchConfigKeys.DEFAULT_BLANK].trim()

    private fun freshnessValue(freshness: WebSearchFreshness): String? = when (freshness) {
        WebSearchFreshness.ANY -> null
        WebSearchFreshness.DAY -> "d1"
        WebSearchFreshness.WEEK -> "w1"
        WebSearchFreshness.MONTH -> "m1"
        WebSearchFreshness.YEAR -> "y1"
    }

    private companion object {
        private const val SEARCH_URL = "https://customsearch.googleapis.com/customsearch/v1"
        private const val DAY_BUDGET_KEY = "google-cse:day"
        private const val DAY_LIMIT = 100L
    }
}
