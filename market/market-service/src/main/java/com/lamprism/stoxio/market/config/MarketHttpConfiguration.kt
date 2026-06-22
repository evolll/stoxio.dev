package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.config.ConfigProvider
import java.io.InputStream
import org.apache.hc.client5.http.config.RequestConfig
import org.apache.hc.client5.http.cookie.BasicCookieStore
import org.apache.hc.client5.http.impl.classic.HttpClients
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager
import org.apache.hc.core5.util.Timeout
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.http.InvalidMediaTypeException
import org.springframework.http.MediaType
import org.springframework.http.client.ClientHttpResponse
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory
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
class MarketHttpConfiguration(
    private val configProvider: ConfigProvider
) {

    private val log = LoggerFactory.getLogger(MarketHttpConfiguration::class.java)

    /**
     * Shared cookie store backing the EastMoney visitor identity. EastMoney's push2 quote gate rejects
     * requests without browser visitor cookies, and those cookies are never sent via `Set-Cookie` (a
     * browser sets them from page JavaScript), so they are seeded into this store programmatically (see
     * `EastMoneyCookieIdentity`). The store is shared with the captcha client so the unblock flow and
     * the quote requests use the same identity. Cookies are domain-scoped to `eastmoney.com`, so other
     * upstreams (Sina, Tencent, Yahoo, etc.) are unaffected.
     */
    @Bean
    fun eastMoneyCookieStore(): BasicCookieStore {
        return BasicCookieStore()
    }

    @Bean
    fun restClient(eastMoneyCookieStore: BasicCookieStore): RestClient {
        val connManager = PoolingHttpClientConnectionManager()
        connManager.defaultMaxPerRoute = 10
        connManager.maxTotal = 50

        val httpClient = HttpClients.custom()
            .setConnectionManager(connManager)
            .setDefaultCookieStore(eastMoneyCookieStore)
            .setDefaultCredentialsProvider(ConfiguredProxyCredentialsProvider(configProvider))
            .setRoutePlanner(ConfiguredProxyRoutePlanner(configProvider))
            .setDefaultRequestConfig(
                RequestConfig.custom()
                    .setConnectionRequestTimeout(Timeout.ofSeconds(10))
                    .setResponseTimeout(Timeout.ofSeconds(30))
                    .setRedirectsEnabled(true)
                    .build(),
            )
            .build()

        val requestFactory = HttpComponentsClientHttpRequestFactory(httpClient)

        return RestClient.builder()
            .requestFactory(requestFactory)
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
            .defaultHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.7")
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
    }
}
