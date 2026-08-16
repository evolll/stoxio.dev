package com.lamprism.stoxio.network.defense

import org.springframework.http.HttpHeaders

/**
 * Status-only response captured by [ChannelBoundHttpClient] when the caller does not need the body.
 *
 * @author RollW
 */
data class ChannelBoundHttpStatus(
    val statusCode: Int,
    val headers: HttpHeaders,
)
