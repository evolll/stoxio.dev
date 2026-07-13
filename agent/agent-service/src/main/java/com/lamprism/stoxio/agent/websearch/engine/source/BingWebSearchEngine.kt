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
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.Base64

/**
 * Searches Bing's public HTML endpoint.
 *
 * @author RollW
 */
@Component
class BingWebSearchEngine : WebSearchEngine {
    override val id: String = "bing"
    override val qualityWeight: Int = 80
    override val minimumRequestInterval: Duration = Duration.ofMillis(1_500)

    override fun createRequest(request: WebSearchRequest): WebSearchHttpRequest = WebSearchHttpRequest(
        HttpMethod.GET,
        UriComponentsBuilder.fromUriString(SEARCH_URL)
            .queryParam("q", request.query)
            .queryParam("adlt", "moderate")
            .queryParam("mkt", marketFor(request.query))
            .build()
            .encode()
            .toUri(),
        headers = mapOf("Accept-Language" to acceptLanguageFor(request.query)),
    )

    override fun parse(response: WebSearchHttpResponse): List<WebSearchEngineResult> =
        Jsoup.parse(response.body).select("ol#b_results > li.b_algo").mapNotNull { element ->
            val link = element.selectFirst("h2 a[href]") ?: return@mapNotNull null
            WebSearchEngineResult(
                link.text().trim(),
                resolveResultUrl(link.attr("href").trim()),
                element.selectFirst("p")?.text()?.trim().orEmpty(),
            ).takeIf { result -> result.title.isNotBlank() && result.url.isNotBlank() }
        }

    private fun resolveResultUrl(url: String): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        if (uri.host != BING_HOST || uri.path != REDIRECT_PATH) {
            return url
        }
        val encoded = queryValue(uri.rawQuery, REDIRECT_PARAMETER) ?: return url
        if (!encoded.startsWith(REDIRECT_PREFIX)) {
            return url
        }
        return decodeBase64Url(encoded.removePrefix(REDIRECT_PREFIX)) ?: url
    }

    private fun marketFor(query: String): String =
        if (containsHanCharacter(query)) CHINESE_MARKET else DEFAULT_MARKET

    private fun acceptLanguageFor(query: String): String =
        if (containsHanCharacter(query)) CHINESE_ACCEPT_LANGUAGE else DEFAULT_ACCEPT_LANGUAGE

    private fun containsHanCharacter(query: String): Boolean = query.any { character ->
        Character.UnicodeScript.of(character.code) == Character.UnicodeScript.HAN
    }

    private fun queryValue(rawQuery: String?, name: String): String? {
        if (rawQuery.isNullOrBlank()) {
            return null
        }
        return rawQuery.split('&').firstNotNullOfOrNull { part ->
            val separator = part.indexOf('=')
            if (separator < 0 || part.substring(0, separator) != name) {
                null
            } else {
                URLDecoder.decode(part.substring(separator + 1), StandardCharsets.UTF_8)
            }
        }
    }

    private fun decodeBase64Url(value: String): String? = runCatching {
        val padded = StringBuilder(value)
        while (padded.length % BASE64_BLOCK_SIZE != 0) {
            padded.append(PADDING_CHARACTER)
        }
        Base64.getUrlDecoder().decode(padded.toString()).toString(StandardCharsets.UTF_8)
    }.getOrNull()

    private companion object {
        private const val SEARCH_URL = "https://www.bing.com/search"
        private const val CHINESE_MARKET = "zh-CN"
        private const val DEFAULT_MARKET = "en-US"
        private const val CHINESE_ACCEPT_LANGUAGE = "zh-CN,zh;q=0.9"
        private const val DEFAULT_ACCEPT_LANGUAGE = "en-US,en;q=0.9"
        private const val BING_HOST = "www.bing.com"
        private const val REDIRECT_PATH = "/ck/a"
        private const val REDIRECT_PARAMETER = "u"
        private const val REDIRECT_PREFIX = "a1"
        private const val BASE64_BLOCK_SIZE = 4
        private const val PADDING_CHARACTER = '='
    }
}
