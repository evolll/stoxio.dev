package com.lamprism.stoxio.agent.websearch.fetch

import com.lamprism.stoxio.agent.websearch.cache.WebPageDocumentCache
import com.lamprism.stoxio.common.content.ReadableContentExtractor
import com.lamprism.stoxio.network.defense.DefenseCleared
import com.lamprism.stoxio.network.defense.DefenseDeferred
import com.lamprism.stoxio.network.defense.DefenseFailed
import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceHealthKey
import com.lamprism.stoxio.network.health.SourceHealthMonitor
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.health.SourceRequestPermit
import com.lamprism.stoxio.network.http.ExternalHttpRequestAttributes
import com.lamprism.stoxio.network.http.ExternalUrlPolicy
import com.lamprism.stoxio.network.http.ExternalUrlTarget
import com.lamprism.stoxio.network.http.PinnedDnsRouting
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import org.jsoup.Jsoup
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.client.ClientHttpResponse
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient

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
    private val documentCache: WebPageDocumentCache,
    private val healthMonitor: SourceHealthMonitor,
    private val sourceDefenseChain: SourceDefenseChain,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
) : WebPageFetcher {
    private val urlPolicy = ExternalUrlPolicy()

    override fun fetch(url: String, offset: Int, maxChars: Int): WebFetchedPage {
        val initialTarget = urlPolicy.resolveAllowedTarget(url)
            ?: throw WebFetchException(
                WebFetchFailureKind.INVALID_URL,
                "The URL must be a public HTTP or HTTPS address.",
            )
        val requestedUrl = initialTarget.uri.toString()
        documentCache.find(requestedUrl)?.let { document ->
            return slice(document, offset, maxChars)
        }

        val healthKey = SourceHealthKey(HEALTH_SCOPE, initialTarget.uri.host.lowercase(Locale.ROOT))
        val requestContext = SourceRequestContext.forKey(healthKey)
        val permit = healthMonitor.tryAcquire(healthKey, requestContext)
            ?: throw WebFetchException(
                WebFetchFailureKind.SOURCE_COOLDOWN,
                "This website is temporarily in cooldown after recent access failures.",
            )
        val future = CompletableFuture.supplyAsync({ fetchDocument(initialTarget, requestContext) }, executor)
        val document = try {
            future.get(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            fail(
                permit,
                WebFetchException(WebFetchFailureKind.TIMEOUT, "Fetching the page timed out."),
            )
        } catch (_: InterruptedException) {
            future.cancel(true)
            Thread.currentThread().interrupt()
            fail(
                permit,
                WebFetchException(WebFetchFailureKind.INTERRUPTED, "Fetching the page was interrupted."),
            )
        } catch (cause: ExecutionException) {
            fail(
                permit,
                (cause.cause as? WebFetchException)
                    ?: WebFetchException(WebFetchFailureKind.FETCH_FAILED, "Fetching the page failed."),
            )
        }
        healthMonitor.recordSuccess(permit)

        val page = slice(document, offset, maxChars)
        documentCache.put(requestedUrl, document)
        if (document.url != requestedUrl) {
            documentCache.put(document.url, document)
        }
        return page
    }

    private fun fetchDocument(
        initialTarget: ExternalUrlTarget,
        requestContext: SourceRequestContext,
    ): WebPageDocument {
        val fetched = fetchFollowingRedirects(initialTarget, 0, requestContext)
        val channelId = requestContext.channelId ?: ExternalHttpRequestAttributes.DIRECT_CHANNEL_ID
        val outcome = sourceDefenseChain.analyze(
            initialTarget.uri.host,
            channelId,
            fetched.statusCode,
            fetched.body,
        )
        if (outcome is DefenseFailed || outcome is DefenseDeferred) {
            val vendor = if (outcome is DefenseFailed) outcome.challengeVendor else null
            throw WebFetchException(
                WebFetchFailureKind.BOT_CHALLENGE,
                "The page presented a ${vendor?.lowercase() ?: "bot"} challenge.",
                statusCode = fetched.statusCode,
                challengeVendor = vendor,
            )
        }
        check(outcome is DefenseCleared)
        val content = contentExtractor.extract(fetched.body, fetched.uri.toString())
            ?: throw WebFetchException(
                WebFetchFailureKind.NO_READABLE_CONTENT,
                "The page has no readable text content or requires client-side rendering.",
            )
        return WebPageDocument(
            fetched.uri.toString(),
            Jsoup.parse(fetched.body, fetched.uri.toString()).title().trim().takeIf { title -> title.isNotBlank() },
            content,
        )
    }

    private fun slice(document: WebPageDocument, offset: Int, maxChars: Int): WebFetchedPage {
        val safeOffset = offset.coerceIn(0, document.content.length)
        val safeLimit = maxChars.coerceAtLeast(1)
        val endOffset = (safeOffset.toLong() + safeLimit)
            .coerceAtMost(document.content.length.toLong())
            .toInt()
        val nextOffset = endOffset.takeIf { end -> end < document.content.length }
        return WebFetchedPage(
            document.url,
            document.title,
            document.content.substring(safeOffset, endOffset),
            safeOffset,
            nextOffset,
            document.content.length,
            nextOffset != null,
        )
    }

    private fun fetchFollowingRedirects(
        target: ExternalUrlTarget,
        redirectCount: Int,
        requestContext: SourceRequestContext,
    ): PageResponse {
        val response = pinnedDnsRouting.withPinnedTarget(target) {
            restClient.get()
                .uri(target.uri)
                .attribute(ExternalHttpRequestAttributes.DISABLE_REDIRECTS, true)
                .attribute(ExternalHttpRequestAttributes.SOURCE_REQUEST_CONTEXT, requestContext)
                .exchange { _, clientResponse -> responseOf(clientResponse) }
        }
        if (response is RedirectResponse) {
            if (redirectCount >= MAX_REDIRECTS) {
                throw WebFetchException(
                    WebFetchFailureKind.REDIRECT_LIMIT,
                    "The page exceeded the redirect limit.",
                )
            }
            val nextTarget = urlPolicy.resolveAllowedRedirectTarget(target.uri, response.location)
                ?: throw WebFetchException(
                    WebFetchFailureKind.DISALLOWED_REDIRECT,
                    "The page redirected to a disallowed URL.",
                )
            return fetchFollowingRedirects(nextTarget, redirectCount + 1, requestContext)
        }
        val body = response as PageBodyResponse
        return PageResponse(target.uri, body.statusCode, body.body)
    }

    private fun responseOf(response: ClientHttpResponse): ExchangeResponse {
        val status = response.statusCode
        if (status.is3xxRedirection) {
            return RedirectResponse(response.headers.location?.toString())
        }
        if (!status.is2xxSuccessful) {
            throw statusFailure(status.value(), response.headers)
        }
        if (!isSupportedContentType(response.headers.contentType)) {
            throw WebFetchException(
                WebFetchFailureKind.UNSUPPORTED_CONTENT,
                "The page does not provide readable HTML or text content.",
            )
        }
        return PageBodyResponse(status.value(), readBoundedBody(response))
    }

    private fun statusFailure(statusCode: Int, headers: HttpHeaders): WebFetchException {
        val kind = when (statusCode) {
            401, 407 -> WebFetchFailureKind.AUTHENTICATION_REQUIRED
            403, 412, 451 -> WebFetchFailureKind.ACCESS_RESTRICTED
            429 -> WebFetchFailureKind.RATE_LIMITED
            in 500..599 -> WebFetchFailureKind.SERVER_ERROR
            else -> WebFetchFailureKind.HTTP_ERROR
        }
        return WebFetchException(
            kind,
            "The page returned HTTP $statusCode.",
            statusCode,
            retryAfter(headers),
        )
    }

    private fun retryAfter(headers: HttpHeaders): Duration? = headers.getFirst(HttpHeaders.RETRY_AFTER)
        ?.trim()
        ?.toLongOrNull()
        ?.takeIf { seconds -> seconds >= 0 }
        ?.let(Duration::ofSeconds)

    private fun readBoundedBody(response: ClientHttpResponse): String {
        val contentLength = response.headers.contentLength
        if (contentLength > MAX_RESPONSE_BYTES) {
            throw WebFetchException(
                WebFetchFailureKind.CONTENT_TOO_LARGE,
                "The page is too large to fetch.",
            )
        }
        val bytes = response.body.readNBytes(MAX_RESPONSE_BYTES + 1)
        if (bytes.size > MAX_RESPONSE_BYTES) {
            throw WebFetchException(
                WebFetchFailureKind.CONTENT_TOO_LARGE,
                "The page is too large to fetch.",
            )
        }
        return decodeBody(bytes, response.headers.contentType)
    }

    private fun fail(permit: SourceRequestPermit, cause: WebFetchException): Nothing {
        val sourceFailureKind = when (cause.kind) {
            WebFetchFailureKind.ACCESS_RESTRICTED,
            WebFetchFailureKind.BOT_CHALLENGE,
                -> SourceFailureKind.ACCESS_DENIED

            WebFetchFailureKind.RATE_LIMITED -> SourceFailureKind.RATE_LIMITED
            WebFetchFailureKind.TIMEOUT,
            WebFetchFailureKind.SERVER_ERROR,
            WebFetchFailureKind.FETCH_FAILED,
                -> SourceFailureKind.TRANSIENT

            else -> null
        }
        if (sourceFailureKind == null) {
            healthMonitor.recordSuccess(permit)
        } else {
            runDefenseChain(permit, cause, sourceFailureKind)
            healthMonitor.recordFailure(permit, sourceFailureKind, cause.retryAfter)
        }
        throw cause
    }

    private fun runDefenseChain(
        permit: SourceRequestPermit,
        cause: WebFetchException,
        sourceFailureKind: SourceFailureKind,
    ) {
        if (sourceFailureKind != SourceFailureKind.ACCESS_DENIED) {
            return
        }
        val channelId = permit.requestContext?.channelId
            ?: permit.key.channelId
            ?: ExternalHttpRequestAttributes.DIRECT_CHANNEL_ID
        sourceDefenseChain.execute(
            permit.key.name,
            channelId,
            sourceFailureKind,
            cause.retryAfter,
            cause.challengeVendor,
        )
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
        val statusCode: Int,
        val body: String,
    ) : ExchangeResponse

    private data class PageResponse(
        val uri: URI,
        val statusCode: Int,
        val body: String,
    )

    private companion object {
        private const val HEALTH_SCOPE = "web-fetch"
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
