package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.network.http.ExternalHttpChannelRegistry
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.http.ExternalHttpRequestFactory
import com.lamprism.stoxio.network.http.SourceHttpException
import com.lamprism.stoxio.network.profile.BrowserRequestProfileInterceptor
import com.lamprism.stoxio.network.profile.BrowserRequestProfileResolver
import java.io.InputStream
import java.time.Duration
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import org.springframework.http.HttpHeaders
import org.springframework.http.InvalidMediaTypeException
import org.springframework.http.MediaType
import org.springframework.http.client.ClientHttpResponse
import org.springframework.http.converter.ByteArrayHttpMessageConverter
import org.springframework.http.converter.StringHttpMessageConverter
import org.springframework.web.client.RestClient

/**
 * Supplies the shared [RestClient] backed by Apache HttpClient 5. Configured with browser-like
 * headers, connection pooling, and sensible timeouts.
 *
 * @author RollW
 */
@Configuration
class MarketHttpConfiguration {

    private val log = LoggerFactory.getLogger(MarketHttpConfiguration::class.java)

    @Bean
    @Primary
    fun restClient(
        channelRegistry: ExternalHttpChannelRegistry,
        browserRequestProfileResolver: BrowserRequestProfileResolver,
    ): RestClient {
        return RestClient.builder()
            .requestFactory(ExternalHttpRequestFactory(channelRegistry))
            .defaultStatusHandler({ status -> status.isError }) { _, response ->
                throw sourceHttpException(response)
            }
            .requestInterceptor(BrowserRequestProfileInterceptor(browserRequestProfileResolver))
            .requestInterceptor { request, body, execution ->
                sanitizeContentType(execution.execute(request, body))
            }
            .configureMessageConverters { builder ->
                val byteArrayConverter = ByteArrayHttpMessageConverter()
                byteArrayConverter.supportedMediaTypes = listOf(MediaType.ALL)
                builder.withStringConverter(StringHttpMessageConverter(Charsets.UTF_8))
                builder.addCustomConverter(byteArrayConverter)
            }
            .defaultHeader("User-Agent", USER_AGENT)
            .defaultHeader(
                "Accept",
                "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.7"
            )
            .defaultHeader("Accept-Language", "zh-CN,zh;q=0.9")
            .defaultHeader("Cache-Control", "no-cache")
            .defaultHeader("Pragma", "no-cache")
            .defaultHeader("DNT", "1")
            .defaultHeader("sec-ch-ua", "\"Chromium\";v=\"148\", \"Google Chrome\";v=\"148\", \"Not/A)Brand\";v=\"99\"")
            .defaultHeader("sec-ch-ua-mobile", "?0")
            .defaultHeader("sec-ch-ua-platform", "\"macOS\"")
            .defaultHeader("Sec-Fetch-Dest", "document")
            .defaultHeader("Sec-Fetch-Mode", "navigate")
            .defaultHeader("Sec-Fetch-Site", "none")
            .defaultHeader("Sec-Fetch-User", "?1")
            .defaultHeader("Upgrade-Insecure-Requests", "1")
            .defaultHeader("Connection", "keep-alive")
            .build()
    }

    @Bean
    fun externalHttpClient(restClient: RestClient): ExternalHttpClient {
        return ExternalHttpClient(restClient)
    }

    private fun sourceHttpException(response: ClientHttpResponse): SourceHttpException {
        val statusCode = response.statusCode.value()
        val bodyText = runCatching {
            String(response.body.readNBytes(MAX_ERROR_BODY_BYTES), Charsets.UTF_8)
        }.getOrDefault("")
        val message = buildString {
            append("Upstream returned HTTP ")
            append(statusCode)
            if (bodyText.isNotBlank()) {
                append(": ")
                append(bodyText.trim().take(MAX_ERROR_MESSAGE_LENGTH))
            }
        }
        return SourceHttpException(
            statusCode,
            message,
            retryAfter(response.headers),
        )
    }

    private fun retryAfter(headers: HttpHeaders): Duration? =
        headers.getFirst(HttpHeaders.RETRY_AFTER)
            ?.trim()
            ?.toLongOrNull()
            ?.takeIf { seconds -> seconds >= 0 }
            ?.let(Duration::ofSeconds)

    /**
     * Guards against upstreams that emit a malformed `Content-Type`. Some EastMoney fund hosts return
     * `application/javascript; charset=UTF-8,gbk` — two charsets joined by a comma — which is not a
     * valid media-type token, so Spring's [MediaType] parser throws [InvalidMediaTypeException] while
     * selecting a message converter and the whole read fails. Since every collector shares this one
     * client, the fix lives here rather than in each of the ~30 call sites: when the header does not
     * parse, it is rewritten to the bare base type (parameters dropped), letting the String converter
     * fall back to its default UTF-8. A well-formed header is left untouched.
     */
    private fun sanitizeContentType(response: ClientHttpResponse): ClientHttpResponse {
        val raw = response.headers.getFirst(HttpHeaders.CONTENT_TYPE) ?: return response
        val sanitized = try {
            MediaType.parseMediaType(raw)
            return response // already valid — leave the response as-is
        } catch (_: InvalidMediaTypeException) {
            // Keep the leading "type/subtype", drop the malformed parameters after the first ';'.
            val base = raw.substringBefore(';').trim()
            runCatching { MediaType.parseMediaType(base) }.getOrNull()
                ?: MediaType.APPLICATION_OCTET_STREAM
        }
        log.debug("Rewrote malformed Content-Type '{}' to '{}'", raw, sanitized)
        return SanitizedContentTypeResponse(response, sanitized)
    }

    /**
     * Wraps a [ClientHttpResponse] to override only its `Content-Type`, leaving the body stream and
     * every other header untouched. Used by [sanitizeContentType] to replace a header value that
     * Spring's media-type parser would otherwise reject.
     */
    private class SanitizedContentTypeResponse(
        private val delegate: ClientHttpResponse,
        contentType: MediaType,
    ) : ClientHttpResponse by delegate {

        private val patchedHeaders = HttpHeaders().apply {
            putAll(delegate.headers)
            this.contentType = contentType
        }

        override fun getHeaders(): HttpHeaders = patchedHeaders

        override fun getBody(): InputStream = delegate.body
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
                    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/148.0.0.0 Safari/537.36"
        private const val MAX_ERROR_BODY_BYTES = 4096
        private const val MAX_ERROR_MESSAGE_LENGTH = 200
    }
}
