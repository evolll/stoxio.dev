package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.http.OutboundHttpRequest
import com.lamprism.stoxio.network.http.OutboundHttpStream
import java.time.Duration

/**
 * Executes the configured defense steps for one request and returns a single [DefenseOutcome].
 *
 * A RETRY step restarts the route from the first step with a bounded attempt limit. Terminal steps
 * produce the only result of the run. Request-path runs carry the actual transport response in their
 * SUCCEEDED and RECOVERED outcomes; recovery-path runs only classify and repair a failed signal.
 *
 * @author RollW
 */
interface SourceDefenseChain {

    /**
     * Runs the full request lifecycle for [request] and returns the final response or failure.
     */
    fun execute(request: OutboundHttpRequest): DefenseOutcome

    /**
     * Runs the recovery lifecycle for a pre-selected host and channel with no transport request.
     */
    fun execute(host: String, channelId: String): DefenseOutcome

    /**
     * Classifies an already fetched response body against the host route.
     */
    fun analyze(host: String, channelId: String, statusCode: Int, body: String): DefenseOutcome

    /**
     * Runs the recovery lifecycle for a classified failure on the given host and channel.
     */
    fun execute(
        host: String,
        channelId: String,
        failureKind: SourceFailureKind,
        retryAfter: Duration? = null,
        challengeVendor: String? = null,
    ): DefenseOutcome

    /**
     * Executes [request] and streams the response body to [handler].
     *
     * The handler runs inside the transport callback, so it can parse large bodies incrementally
     * without buffering the full response. The stream must not be used after the handler returns.
     */
    fun <T> executeStreaming(
        request: OutboundHttpRequest,
        handler: (OutboundHttpStream) -> T,
    ): T
}
