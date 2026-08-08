package com.lamprism.stoxio.agent.websearch.engine.source

import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngine
import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngineResult
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpRequest
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpResponse
import com.lamprism.stoxio.agent.websearch.engine.WebSearchSourceException
import com.lamprism.stoxio.agent.websearch.model.WebSearchFreshness
import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import com.lamprism.stoxio.network.health.SourceFailureKind
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import org.jsoup.parser.Parser
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Searches Startpage using its current form token.
 *
 * @author RollW
 */
@Component
class StartpageWebSearchEngine(
    private val tokenProvider: StartpageSearchTokenProvider,
    private val objectMapper: ObjectMapper,
) : WebSearchEngine {
    override val id: String = "startpage"
    override val qualityWeight: Int = 70

    override fun createRequest(request: WebSearchRequest): WebSearchHttpRequest = WebSearchHttpRequest(
        HttpMethod.POST,
        URI.create(SEARCH_URL),
        headers = mapOf(
            "Content-Type" to "application/x-www-form-urlencoded",
            "Origin" to BASE_URL,
            "Referer" to HOME_URL,
            "Cookie" to PREFERENCES_COOKIE,
        ),
        body = formBody(request),
    )

    override fun parse(response: WebSearchHttpResponse): List<WebSearchEngineResult> {
        if (response.body.contains(CAPTCHA_PATH)) {
            throw WebSearchSourceException(SourceFailureKind.CAPTCHA, "Startpage presented a CAPTCHA.")
        }
        val payload = parsePayload(response.body)
        return payload.path("render").path("presenter").path("regions").path("mainline")
            .flatMap { section ->
                if (section.path("display_type").asString() != WEB_RESULT_TYPE) {
                    emptyList()
                } else {
                    section.path("results").mapNotNull(::toResult)
                }
            }
    }

    private fun parsePayload(body: String): JsonNode {
        val start = body.indexOf(RESULT_START)
        if (start < 0) {
            throw WebSearchSourceException(SourceFailureKind.INVALID_RESPONSE, "Startpage result payload is missing.")
        }
        val contentStart = start + RESULT_START.length
        val end = body.indexOf(RESULT_END, contentStart)
        if (end < 0) {
            throw WebSearchSourceException(
                SourceFailureKind.INVALID_RESPONSE,
                "Startpage result payload is incomplete."
            )
        }
        val json = "{${body.substring(contentStart, end)}}}"
        return runCatching { objectMapper.readTree(json) }
            .getOrElse {
                throw WebSearchSourceException(
                    SourceFailureKind.INVALID_RESPONSE,
                    "Invalid Startpage result payload."
                )
            }
    }

    private fun toResult(entry: JsonNode): WebSearchEngineResult? = WebSearchEngineResult(
        Parser.unescapeEntities(entry.path("title").asString(), false).trim(),
        entry.path("clickUrl").asString().trim(),
        Parser.unescapeEntities(entry.path("description").asString(), false).trim(),
    ).takeIf { result -> result.title.isNotBlank() && result.url.isNotBlank() }

    private fun formBody(request: WebSearchRequest): String {
        val fields = linkedMapOf(
            "query" to request.query,
            "cat" to "web",
            "t" to "device",
            "sc" to tokenProvider.token(),
            "with_date" to freshnessValue(request.freshness),
            "abd" to "1",
            "abe" to "1",
            "qsr" to "all",
            "qadf" to "moderate",
            "language" to "english",
            "lui" to "english",
        )
        return fields.entries.joinToString("&") { entry ->
            "${encode(entry.key)}=${encode(entry.value)}"
        }
    }

    private fun freshnessValue(freshness: WebSearchFreshness): String = when (freshness) {
        WebSearchFreshness.ANY -> ""
        WebSearchFreshness.DAY -> "d"
        WebSearchFreshness.WEEK -> "w"
        WebSearchFreshness.MONTH -> "m"
        WebSearchFreshness.YEAR -> "y"
    }

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)

    private companion object {
        private const val BASE_URL = "https://www.startpage.com"
        private const val HOME_URL = "$BASE_URL/"
        private const val SEARCH_URL = "$BASE_URL/sp/search"
        private const val CAPTCHA_PATH = "/sp/captcha"
        private const val WEB_RESULT_TYPE = "web-google"
        private const val RESULT_START = "React.createElement(UIStartpage.AppSerpWeb, {"
        private const val RESULT_END = "}})"
        private const val PREFERENCES_COOKIE =
            "preferences=date_timeEEEworldN1Nenable_post_methodEEE1N1Nnum_of_resultsEEE10"
    }
}
