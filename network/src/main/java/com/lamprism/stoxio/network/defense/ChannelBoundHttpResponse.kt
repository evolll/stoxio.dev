package com.lamprism.stoxio.network.defense

import org.springframework.http.HttpHeaders

/**
 * Raw HTTP response captured by [ChannelBoundHttpClient].
 *
 * @author RollW
 */
data class ChannelBoundHttpResponse(
    val statusCode: Int,
    val body: String,
    val headers: HttpHeaders,
)
