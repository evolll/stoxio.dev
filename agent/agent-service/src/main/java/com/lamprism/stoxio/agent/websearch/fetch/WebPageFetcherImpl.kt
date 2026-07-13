package com.lamprism.stoxio.agent.websearch.fetch

import com.lamprism.stoxio.network.http.ExternalHttpRequestAttributes
import com.lamprism.stoxio.network.http.ExternalUrlPolicy
import com.lamprism.stoxio.common.content.ReadableContentExtractor
import com.lamprism.stoxio.network.http.ExternalUrlTarget
import com.lamprism.stoxio.network.http.PinnedDnsRouting
import org.jsoup.Jsoup
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.client.ClientHttpResponse
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Fetches bounded public web pages with redirect and SSRF protections.
 *
 * @author RollW
 */
@Component
class WebPageFetcherImpl(
    @param:Qualifier("agentWebRestClient") private val restClient: RestClient,
    private val contentExtractor: ReadableContentExtractor,
    private val pinnedDnsRouting: PinnedDnsRouting,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
) : WebPageFetcher {
    private val urlPolicy = ExternalUrlPolicy()

    override fun fetch(url: String, maxChars: Int): WebFetchedPage {
        val initialTarget = urlPolicy.resolveAllowedTarget(url)
            ?: throw WebFetchException("The URL must be a public HTTP or HTTPS address.")
        val future = CompletableFuture.supplyAsync({ fetchPage(initialTarget, maxChars) }, executor)
        return try {
            future.get(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            throw WebFetchException("Fetching the page timed out.")
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw WebFetchException("Fetching the page was interrupted.")
        } catch (cause: ExecutionException) {
            throw (cause.cause as? WebFetchException)
                ?: WebFetchException("Fetching the page failed.")
        }
    }

    private fun fetchPage(initialTarget: ExternalUrlTarget, maxChars: Int): WebFetchedPage {
        val fetched = fetchFollowingRedirects(initialTarget, 0)
        val content = contentExtractor.extract(fetched.body, fetched.uri.toString())
            ?: throw WebFetchException("The page has no readable text content.")
        val truncated = content.length > maxChars
        return WebFetchedPage(
            fetched.uri.toString(),
            Jsoup.parse(fetched.body, fetched.uri.toString()).title().trim().takeIf { title -> title.isNotBlank() },
            content.take(maxChars).trimEnd(),
            truncated,
        )
    }

    private fun fetchFollowingRedirects(target: ExternalUrlTarget, redirectCount: Int): PageResponse {
        val response = pinnedDnsRouting.withPinnedTarget(target) {
            restClient.get()
                .uri(target.uri)
                .attribute(ExternalHttpRequestAttributes.DISABLE_REDIRECTS, true)
                .exchange { _, clientResponse -> responseOf(clientResponse) }
        }
        if (response is RedirectResponse) {
            if (redirectCount >= MAX_REDIRECTS) {
                throw WebFetchException("The page exceeded the redirect limit.")
            }
            val nextTarget = urlPolicy.resolveAllowedRedirectTarget(target.uri, response.location)
                ?: throw WebFetchException("The page redirected to a disallowed URL.")
            return fetchFollowingRedirects(nextTarget, redirectCount + 1)
        }
        return PageResponse(target.uri, (response as PageBodyResponse).body)
    }

    private fun responseOf(response: ClientHttpResponse): ExchangeResponse {
        val status = response.statusCode
        if (status.is3xxRedirection) {
            return RedirectResponse(response.headers.location?.toString())
        }
        if (!status.is2xxSuccessful) {
            throw WebFetchException("The page returned HTTP ${status.value()}.")
        }
        if (!isSupportedContentType(response.headers.contentType)) {
            throw WebFetchException("The page does not provide readable HTML or text content.")
        }
        return PageBodyResponse(readBoundedBody(response))
    }

    private fun readBoundedBody(response: ClientHttpResponse): String {
        val contentLength = response.headers.contentLength
        if (contentLength > MAX_RESPONSE_BYTES) {
            throw WebFetchException("The page is too large to fetch.")
        }
        val bytes = response.body.readNBytes(MAX_RESPONSE_BYTES + 1)
        if (bytes.size > MAX_RESPONSE_BYTES) {
            throw WebFetchException("The page is too large to fetch.")
        }
        return decodeBody(bytes, response.headers.contentType)
    }

    private fun decodeBody(bytes: ByteArray, contentType: MediaType?): String {
        contentType?.charset?.let { charset -> return String(bytes, charset) }
        charsetDeclaredInHtml(bytes)?.let { charset -> return String(bytes, charset) }
        return decodeUtf8Strictly(bytes) ?: String(bytes, GB18030)
    }

    private fun charsetDeclaredInHtml(bytes: ByteArray): Charset? {
        val sampleLength = bytes.size.coerceAtMost(CHARSET_SCAN_BYTES)
        val sample = String(bytes, 0, sampleLength, StandardCharsets.ISO_8859_1)
        val lowerCaseSample = sample.lowercase(Locale.ROOT)
        var searchFrom = 0
        while (searchFrom < lowerCaseSample.length) {
            val marker = lowerCaseSample.indexOf(CHARSET_MARKER, searchFrom)
            if (marker < 0) {
                return null
            }
            val charsetName = charsetNameAfter(sample, marker + CHARSET_MARKER.length)
            if (charsetName != null) {
                return runCatching { Charset.forName(charsetName) }.getOrNull()
            }
            searchFrom = marker + CHARSET_MARKER.length
        }
        return null
    }

    private fun charsetNameAfter(value: String, start: Int): String? {
        var cursor = start
        while (cursor < value.length && value[cursor].isWhitespace()) {
            cursor++
        }
        if (cursor >= value.length || value[cursor] != '=') {
            return null
        }
        cursor++
        while (cursor < value.length && value[cursor].isWhitespace()) {
            cursor++
        }
        if (cursor < value.length && (value[cursor] == '"' || value[cursor] == '\'')) {
            cursor++
        }
        val nameStart = cursor
        while (cursor < value.length && isCharsetNameCharacter(value[cursor])) {
            cursor++
        }
        return value.substring(nameStart, cursor).takeIf { name -> name.isNotBlank() }
    }

    private fun isCharsetNameCharacter(value: Char): Boolean =
        value.isLetterOrDigit() || value == '-' || value == '_'

    private fun decodeUtf8Strictly(bytes: ByteArray): String? = runCatching {
        StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    }.getOrNull()

    private fun isSupportedContentType(contentType: MediaType?): Boolean {
        if (contentType == null) {
            return true
        }
        return contentType.type == TEXT_TYPE ||
                (contentType.type == APPLICATION_TYPE && contentType.subtype == XHTML_SUBTYPE)
    }

    private sealed interface ExchangeResponse

    private data class RedirectResponse(
        val location: String?,
    ) : ExchangeResponse

    private data class PageBodyResponse(
        val body: String,
    ) : ExchangeResponse

    private data class PageResponse(
        val uri: URI,
        val body: String,
    )

    private companion object {
        private const val FETCH_TIMEOUT_SECONDS = 10L
        private const val MAX_REDIRECTS = 3
        private const val MAX_RESPONSE_BYTES = 1_000_000
        private const val CHARSET_SCAN_BYTES = 16_384
        private const val CHARSET_MARKER = "charset"
        private const val TEXT_TYPE = "text"
        private const val APPLICATION_TYPE = "application"
        private const val XHTML_SUBTYPE = "xhtml+xml"
        private val GB18030: Charset = Charset.forName("GB18030")
    }
}
