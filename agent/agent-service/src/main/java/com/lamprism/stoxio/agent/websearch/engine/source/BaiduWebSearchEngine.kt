package com.lamprism.stoxio.agent.websearch.engine.source

import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngine
import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngineResult
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpRequest
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpResponse
import com.lamprism.stoxio.agent.websearch.engine.WebSearchSourceException
import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import com.lamprism.stoxio.network.health.SourceFailureKind
import org.jsoup.parser.Parser
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Component
import org.springframework.web.util.UriComponentsBuilder
import tools.jackson.databind.ObjectMapper

/**
 * Searches Baidu's JSON endpoint.
 *
 * @author RollW
 */
@Component
class BaiduWebSearchEngine(
    private val objectMapper: ObjectMapper,
) : WebSearchEngine {
    override val id: String = "baidu"
    override val qualityWeight: Int = 85

    override fun createRequest(request: WebSearchRequest): WebSearchHttpRequest = WebSearchHttpRequest(
        HttpMethod.GET,
        UriComponentsBuilder.fromUriString(SEARCH_URL)
            .queryParam("wd", request.query)
            .queryParam("rn", RESULTS_PER_PAGE)
            .queryParam("pn", 0)
            .queryParam("tn", "json")
            .build()
            .encode()
            .toUri(),
    )

    override fun parse(response: WebSearchHttpResponse): List<WebSearchEngineResult> {
        val payload = runCatching { objectMapper.readTree(response.body) }
            .getOrElse { throw WebSearchSourceException(SourceFailureKind.INVALID_RESPONSE, "Invalid Baidu response.") }
        if (payload.path("antiFlag").asInt() == 1) {
            throw WebSearchSourceException(SourceFailureKind.ACCESS_DENIED, "Baidu rejected the request.")
        }
        val entries = payload.path("feed").path("entry")
        if (!entries.isArray) {
            throw WebSearchSourceException(SourceFailureKind.INVALID_RESPONSE, "Baidu response has no result entries.")
        }
        return entries.mapNotNull { entry ->
            val title = Parser.unescapeEntities(entry.path("title").asString(), false).trim()
            val url = entry.path("url").asString().trim()
            WebSearchEngineResult(
                title,
                url,
                Parser.unescapeEntities(entry.path("abs").asString(), false).trim(),
            ).takeIf { result -> result.title.isNotBlank() && result.url.isNotBlank() }
        }
    }

    private companion object {
        private const val SEARCH_URL = "https://www.baidu.com/s"
        private const val RESULTS_PER_PAGE = 10
    }
}
