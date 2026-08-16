package com.lamprism.stoxio.network.http

import org.springframework.http.HttpHeaders

/**
 * Raw response produced by [OutboundHttpClient] for one [OutboundHttpRequest].
 *
 * The status is returned unclassified so the source defense chain owns failure mapping, and the
 * channel id is the channel that actually carried the final response after transport failover.
 *
 * @author RollW
 */
class OutboundHttpResponse(
    val statusCode: Int,
    headers: HttpHeaders,
    body: ByteArray,
    val channelId: String?,
) {

    private val responseHeaders = HttpHeaders()
    private val responseBody = body.copyOf()

    init {
        responseHeaders.putAll(headers)
    }

    val headers: HttpHeaders
        get() = responseHeaders

    val body: ByteArray
        get() = responseBody
}
