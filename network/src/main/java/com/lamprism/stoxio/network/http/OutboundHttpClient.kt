package com.lamprism.stoxio.network.http

/**
 * Unified outbound transport used by the source defense chain.
 *
 * Implementations own RestClient construction, channel selection, TLS handling, cookie storage, and
 * proxy failover. Callers never see those transport concerns; they send one [OutboundHttpRequest] and
 * receive one [OutboundHttpResponse].
 *
 * @author RollW
 */
interface OutboundHttpClient {

    /**
     * Executes [request] through the shared channel transport and returns the raw response.
     */
    fun execute(request: OutboundHttpRequest): OutboundHttpResponse

    /**
     * Executes [request] and hands the response stream to [handler] inside the transport callback.
     *
     * The stream must not be used after [handler] returns. This is intended for large-body callers
     * that can parse incrementally instead of buffering the full response.
     */
    fun <T> executeStreaming(
        request: OutboundHttpRequest,
        handler: (OutboundHttpStream) -> T,
    ): T {
        val response = execute(request)
        return response.body.inputStream().use { stream ->
            handler(
                OutboundHttpStream(
                    statusCode = response.statusCode,
                    headers = response.headers,
                    body = stream,
                    channelId = response.channelId,
                ),
            )
        }
    }
}
