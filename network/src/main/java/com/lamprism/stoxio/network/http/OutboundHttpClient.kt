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
}
