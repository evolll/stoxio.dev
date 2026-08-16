package com.lamprism.stoxio.network.http

import org.springframework.http.HttpHeaders

/**
 * Raw response produced by [OutboundHttpClient] for one [OutboundHttpRequest].
 *
 * The status is returned unclassified so the source defense chain owns failure mapping, and the
 * channel id is the channel that actually carried the final response after transport failover. The
 * body is intentionally not copied: callers must treat it as read-only to avoid an extra full-size
 * buffer in the hot path.
 *
 * @author RollW
 */
class OutboundHttpResponse(
    val statusCode: Int,
    headers: HttpHeaders,
    val body: ByteArray,
    val channelId: String?,
) {

    private val responseHeaders = HttpHeaders().apply { putAll(headers) }

    val headers: HttpHeaders
        get() = responseHeaders
}
