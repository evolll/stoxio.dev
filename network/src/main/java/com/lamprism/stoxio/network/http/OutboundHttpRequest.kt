package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.network.health.SourceRequestContext
import java.net.URI
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod

/**
 * Transport-neutral intent for one outbound HTTP request executed by [OutboundHttpClient].
 *
 * The request carries the identity-sensitive attributes the shared transport needs: the preferred
 * initial channel, the source request context used for channel-bound health recording, the optional
 * strict channel pin used by recovery flows, redirect handling, and the response size bound.
 *
 * @author RollW
 */
class OutboundHttpRequest(
    val uri: URI,
    val method: HttpMethod,
    headers: HttpHeaders = HttpHeaders(),
    body: ByteArray = ByteArray(0),
    val preferredChannelId: String? = null,
    val sourceRequestContext: SourceRequestContext? = null,
    val strictChannelId: String? = null,
    val disableRedirects: Boolean = false,
    val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    val maxResponseBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
) {

    private val requestHeaders = HttpHeaders()
    private val requestBody = body.copyOf()

    init {
        require(uri.host != null) {
            "Outbound requests must target a URI with a host"
        }
        require(uri.scheme == "http" || uri.scheme == "https") {
            "Outbound requests must target an HTTP or HTTPS URI"
        }
        require(maxAttempts > 0) {
            "maxAttempts must be positive"
        }
        require(maxResponseBytes > 0) {
            "maxResponseBytes must be positive"
        }
        requestHeaders.putAll(headers)
    }

    val headers: HttpHeaders
        get() = requestHeaders

    val body: ByteArray
        get() = requestBody

    /**
     * Returns a copy of this request whose preferred channel is [channelId].
     */
    fun withChannel(channelId: String): OutboundHttpRequest =
        OutboundHttpRequest(
            uri = uri,
            method = method,
            headers = headers,
            body = body,
            preferredChannelId = channelId,
            sourceRequestContext = sourceRequestContext,
            strictChannelId = strictChannelId,
            disableRedirects = disableRedirects,
            maxAttempts = maxAttempts,
            maxResponseBytes = maxResponseBytes,
        )

    /**
     * Returns a copy of this request carrying [replacementHeaders].
     */
    fun withHeaders(replacementHeaders: HttpHeaders): OutboundHttpRequest =
        OutboundHttpRequest(
            uri = uri,
            method = method,
            headers = replacementHeaders,
            body = body,
            preferredChannelId = preferredChannelId,
            sourceRequestContext = sourceRequestContext,
            strictChannelId = strictChannelId,
            disableRedirects = disableRedirects,
            maxAttempts = maxAttempts,
            maxResponseBytes = maxResponseBytes,
        )

    companion object {
        const val DEFAULT_MAX_ATTEMPTS = 3
        const val DEFAULT_MAX_RESPONSE_BYTES = 4 * 1024 * 1024
    }
}
