package com.lamprism.stoxio.agent.websearch.engine.source

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.agent.websearch.engine.WebSearchSourceException
import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.http.ResponseBodyTooLargeException
import java.nio.charset.StandardCharsets
import java.time.Duration
import org.jsoup.Jsoup
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.http.HttpStatusCode
import org.springframework.http.client.ClientHttpResponse
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient

/**
 * Caches the anti-automation form token required by Startpage searches.
 *
 * @author RollW
 */
@Component
class StartpageSearchTokenProvider(
    @param:Qualifier("agentWebRestClient") private val restClient: RestClient,
) {
    private val tokens: Cache<String, String> = Caffeine.newBuilder()
        .expireAfterWrite(TOKEN_TTL)
        .build()

    fun token(): String = tokens.get(TOKEN_CACHE_KEY) { fetchToken() }
        ?: throw WebSearchSourceException(SourceFailureKind.INVALID_RESPONSE, "Startpage returned no search token.")

    fun invalidate() {
        tokens.invalidate(TOKEN_CACHE_KEY)
    }

    private fun fetchToken(): String {
        val response = restClient.get()
            .uri(HOME_URL)
            .headers { headers -> headers.set(ACCEPT_LANGUAGE, DEFAULT_ACCEPT_LANGUAGE) }
            .exchange { _, clientResponse ->
                StartpageTokenResponse(
                    clientResponse.statusCode,
                    readBoundedText(clientResponse),
                )
            }
        if (!response.statusCode.is2xxSuccessful) {
            throw WebSearchSourceException(
                failureKindFor(response.statusCode),
                "Startpage token request returned HTTP ${response.statusCode.value()}.",
            )
        }
        val document = Jsoup.parse(response.body)
        if (document.selectFirst("form#challenge-form") != null || response.body.contains(CAPTCHA_PATH)) {
            throw WebSearchSourceException(SourceFailureKind.CAPTCHA, "Startpage presented a CAPTCHA.")
        }
        return document.selectFirst("form#search input[name=sc]")?.attr("value")?.trim()
            ?.takeIf { value -> value.isNotBlank() }
            ?: throw WebSearchSourceException(SourceFailureKind.INVALID_RESPONSE, "Startpage search token is missing.")
    }

    private fun readBoundedText(response: ClientHttpResponse): String {
        if (response.headers.contentLength > MAX_RESPONSE_BYTES) {
            throw ResponseBodyTooLargeException(MAX_RESPONSE_BYTES)
        }
        val bytes = response.body.readNBytes(MAX_RESPONSE_BYTES + 1)
        if (bytes.size > MAX_RESPONSE_BYTES) {
            throw ResponseBodyTooLargeException(MAX_RESPONSE_BYTES)
        }
        val charset = runCatching { response.headers.contentType?.charset }.getOrNull()
            ?: StandardCharsets.UTF_8
        return String(bytes, charset)
    }

    private fun failureKindFor(statusCode: HttpStatusCode): SourceFailureKind = when (statusCode.value()) {
        401, 407 -> SourceFailureKind.AUTHENTICATION_ERROR
        403 -> SourceFailureKind.ACCESS_DENIED
        429 -> SourceFailureKind.RATE_LIMITED
        else -> SourceFailureKind.TRANSIENT
    }

    private data class StartpageTokenResponse(
        val statusCode: HttpStatusCode,
        val body: String,
    )

    private companion object {
        private const val HOME_URL = "https://www.startpage.com/"
        private const val TOKEN_CACHE_KEY = "sc"
        private const val ACCEPT_LANGUAGE = "Accept-Language"
        private const val DEFAULT_ACCEPT_LANGUAGE = "en-US,en;q=0.5"
        private const val CAPTCHA_PATH = "/sp/captcha"
        private const val MAX_RESPONSE_BYTES = 1_000_000
        private val TOKEN_TTL = Duration.ofHours(1)
    }
}
