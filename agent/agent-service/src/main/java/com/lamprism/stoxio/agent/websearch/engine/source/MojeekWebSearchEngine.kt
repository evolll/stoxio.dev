package com.lamprism.stoxio.agent.websearch.engine.source

import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngine
import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngineResult
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpRequest
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpResponse
import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import org.jsoup.Jsoup
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Component
import org.springframework.web.util.UriComponentsBuilder

/**
 * Searches Mojeek's public HTML endpoint.
 *
 * @author RollW
 */
@Component
class MojeekWebSearchEngine : WebSearchEngine {
    override val id: String = "mojeek"
    override val qualityWeight: Int = 60

    override fun createRequest(request: WebSearchRequest): WebSearchHttpRequest = WebSearchHttpRequest(
        HttpMethod.GET,
        UriComponentsBuilder.fromUriString(SEARCH_URL)
            .queryParam("q", request.query)
            .queryParam("safe", 1)
            .build()
            .encode()
            .toUri(),
    )

    override fun parse(response: WebSearchHttpResponse): List<WebSearchEngineResult> =
        Jsoup.parse(response.body).select("ul.results-standard > li").mapNotNull { element ->
            val link = element.selectFirst("a.ob[href]") ?: return@mapNotNull null
            WebSearchEngineResult(
                element.selectFirst("h2 a")?.text()?.trim().orEmpty(),
                link.attr("href").trim(),
                element.selectFirst("p.s")?.text()?.trim().orEmpty(),
            ).takeIf { result -> result.title.isNotBlank() && result.url.isNotBlank() }
        }

    private companion object {
        private const val SEARCH_URL = "https://www.mojeek.com/search"
    }
}
