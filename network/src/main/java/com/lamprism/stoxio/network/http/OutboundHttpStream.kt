package com.lamprism.stoxio.network.http

import java.io.InputStream
import org.springframework.http.HttpHeaders

/**
 * Streaming response handed to an [OutboundHttpClient] body handler.
 *
 * The [body] stream is only valid inside the handler call. The transport owns connection lifecycle
 * and closes the stream after the handler returns.
 *
 * @author RollW
 */
class OutboundHttpStream(
    val statusCode: Int,
    val headers: HttpHeaders,
    val body: InputStream,
    val channelId: String?,
)
