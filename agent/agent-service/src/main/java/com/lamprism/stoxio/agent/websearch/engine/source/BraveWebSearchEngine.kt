package com.lamprism.stoxio.agent.websearch.engine.source

import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngine
import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngineResult
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpRequest
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpResponse
import com.lamprism.stoxio.agent.websearch.model.WebSearchFreshness
import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import org.jsoup.Jsoup
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Component
import org.springframework.web.util.UriComponentsBuilder
import java.time.Duration

/**
 * Searches Brave's public HTML endpoint.
 *
 * @author RollW
 */
@Component
class BraveWebSearchEngine : WebSearchEngine {
    override val id: String = "brave"
    override val qualityWeight: Int = 70
    override val minimumRequestInterval: Duration = Duration.ofMillis(1_500)

    override fun createRequest(request: WebSearchRequest): WebSearchHttpRequest = WebSearchHttpRequest(
        HttpMethod.GET,
        UriComponentsBuilder.fromUriString(SEARCH_URL)
            .queryParam("q", request.query)
            .queryParam("source", "web")
            .apply { freshnessValue(request.freshness)?.let { value -> queryParam("tf", value) } }
            .build()
            .encode()
            .toUri(),
        headers = mapOf("Cookie" to "safesearch=off; useLocation=0; summarizer=0"),
    )

    override fun parse(response: WebSearchHttpResponse): List<WebSearchEngineResult> =
        Jsoup.parse(response.body).select("div.snippet").mapNotNull { element ->
            val link = element.selectFirst("a[href]") ?: return@mapNotNull null
            WebSearchEngineResult(
                element.selectFirst("div.title")?.text()?.trim().orEmpty(),
                link.attr("href").trim(),
                element.selectFirst("div.content")?.text()?.trim().orEmpty(),
            ).takeIf { result -> result.title.isNotBlank() && result.url.isNotBlank() }
        }

    private fun freshnessValue(freshness: WebSearchFreshness): String? = when (freshness) {
        WebSearchFreshness.ANY -> null
        WebSearchFreshness.DAY -> "pd"
        WebSearchFreshness.WEEK -> "pw"
        WebSearchFreshness.MONTH -> "pm"
        WebSearchFreshness.YEAR -> "py"
    }

    private companion object {
        private const val SEARCH_URL = "https://search.brave.com/search"
    }
}
