package com.lamprism.stoxio.agent.websearch.engine.source

import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngine
import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngineResult
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpRequest
import com.lamprism.stoxio.agent.websearch.engine.WebSearchHttpResponse
import com.lamprism.stoxio.agent.websearch.engine.WebSearchSourceException
import com.lamprism.stoxio.agent.websearch.model.WebSearchFreshness
import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import com.lamprism.stoxio.network.health.SourceFailureKind
import org.jsoup.Jsoup
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Component
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Duration

/**
 * Searches DuckDuckGo's no-JavaScript HTML endpoint.
 *
 * @author RollW
 */
@Component
class DuckDuckGoWebSearchEngine : WebSearchEngine {
    override val id: String = "duckduckgo"
    override val qualityWeight: Int = 75
    override val minimumRequestInterval: Duration = Duration.ofSeconds(2)

    override fun createRequest(request: WebSearchRequest): WebSearchHttpRequest = WebSearchHttpRequest(
        HttpMethod.POST,
        URI.create(SEARCH_URL),
        headers = mapOf(
            "Content-Type" to "application/x-www-form-urlencoded",
            "Referer" to REFERER,
            "Sec-Fetch-Site" to "same-origin",
        ),
        body = formBody(request),
    )

    override fun parse(response: WebSearchHttpResponse): List<WebSearchEngineResult> {
        val document = Jsoup.parse(response.body)
        if (document.selectFirst("form#challenge-form") != null) {
            throw WebSearchSourceException(SourceFailureKind.CAPTCHA, "DuckDuckGo presented a CAPTCHA.")
        }
        return document.select("#links div.web-result").mapNotNull { element ->
            val link = element.selectFirst("h2 a[href]") ?: return@mapNotNull null
            WebSearchEngineResult(
                link.text().trim(),
                link.attr("href").trim(),
                element.selectFirst("a.result__snippet")?.text()?.trim().orEmpty(),
            ).takeIf { result -> result.title.isNotBlank() && result.url.isNotBlank() }
        }
    }

    private fun formBody(request: WebSearchRequest): String {
        val fields = linkedMapOf("q" to request.query, "b" to "", "kl" to "wt-wt")
        freshnessValue(request.freshness)?.let { value -> fields["df"] = value }
        return fields.entries.joinToString("&") { entry ->
            "${encode(entry.key)}=${encode(entry.value)}"
        }
    }

    private fun freshnessValue(freshness: WebSearchFreshness): String? = when (freshness) {
        WebSearchFreshness.ANY -> null
        WebSearchFreshness.DAY -> "d"
        WebSearchFreshness.WEEK -> "w"
        WebSearchFreshness.MONTH -> "m"
        WebSearchFreshness.YEAR -> "y"
    }

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)

    private companion object {
        private const val SEARCH_URL = "https://html.duckduckgo.com/html/"
        private const val REFERER = "https://html.duckduckgo.com/"
    }
}
