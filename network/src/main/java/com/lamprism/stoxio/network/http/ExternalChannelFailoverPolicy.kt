package com.lamprism.stoxio.network.http

import org.springframework.http.HttpMethod

/**
 * Decides whether one HTTP status should trigger a same-request failover to another outbound channel.
 *
 * Only idempotent methods are retried so request bodies are never replayed for side-effecting calls.
 *
 * @author RollW
 */
class ExternalChannelFailoverPolicy {

    fun shouldFailover(method: HttpMethod, statusCode: Int): Boolean {
        if (method != HttpMethod.GET && method != HttpMethod.HEAD) {
            return false
        }
        return statusCode in FAILOVER_STATUSES
    }

    companion object {
        private val FAILOVER_STATUSES = setOf(403, 407, 408, 418, 429, 451, 502, 503, 504)
    }
}
