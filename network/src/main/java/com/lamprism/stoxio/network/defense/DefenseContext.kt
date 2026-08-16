package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.http.OutboundHttpRequest
import java.nio.charset.StandardCharsets
import java.time.Duration

/**
 * Mutable state shared by all steps of one defense chain run.
 *
 * Request-path runs carry the [OutboundHttpRequest] and the raw transport response; recovery runs
 * only carry a failure signal. Per-attempt signals are reset between attempts while the first failed
 * channel stays pinned for identity-sensitive recovery work.
 *
 * @author RollW
 */
class DefenseContext(
    val host: String,
    initialChannelId: String,
    val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
) {

    var channelId: String = initialChannelId
        private set

    var attempt: Int = 0
        private set

    var failureKind: SourceFailureKind? = null
        private set

    var retryAfter: Duration? = null
        private set

    var challengeVendor: String? = null
        private set

    var statusCode: Int = 0
        private set

    var body: String? = null
        private set

    var request: OutboundHttpRequest? = null
        private set

    var response: DefenseResponse? = null
        private set

    var failedChannelId: String? = null
        private set

    var succeeded: Boolean = false
        private set

    var recovered: Boolean = false
        private set

    var deferred: Boolean = false
        private set

    var sessionRenewed: Boolean = false
        private set

    var warmupAttempted: Boolean = false
        private set

    var warmupSucceeded: Boolean = false
        private set

    var retryAttempted: Boolean = false
        private set

    var healthRecorded: Boolean = false
        private set

    private val attemptedChannelIds = linkedSetOf<String>()

    fun attachRequest(request: OutboundHttpRequest) {
        this.request = request
    }

    fun updateRequest(request: OutboundHttpRequest) {
        this.request = request
    }

    fun beginAttempt(resetSignals: Boolean = false) {
        attempt++
        attemptedChannelIds.add(channelId)
        if (resetSignals) {
            failureKind = null
            retryAfter = null
            challengeVendor = null
            statusCode = 0
            body = null
            response = null
        }
    }

    fun rotateTo(newChannelId: String) {
        channelId = newChannelId
    }

    fun recordChannelAttempt(channelId: String) {
        attemptedChannelIds.add(channelId)
    }

    fun isChannelAttempted(channelId: String): Boolean =
        channelId in attemptedChannelIds

    fun markFailure(
        failureKind: SourceFailureKind,
        retryAfter: Duration? = null,
        challengeVendor: String? = null,
    ) {
        this.failureKind = failureKind
        this.retryAfter = retryAfter
        this.challengeVendor = challengeVendor
        if (failedChannelId == null) {
            failedChannelId = channelId
        }
    }

    fun markSucceeded() {
        succeeded = true
    }

    fun markRecovered() {
        recovered = true
    }

    fun markDeferred() {
        deferred = true
    }

    fun markSessionRenewed() {
        sessionRenewed = true
    }

    fun markWarmupAttempted(succeeded: Boolean) {
        warmupAttempted = true
        warmupSucceeded = succeeded
    }

    fun markRetryAttempted() {
        retryAttempted = true
    }

    fun markHealthRecorded() {
        healthRecorded = true
    }

    fun setResponse(statusCode: Int, body: String) {
        this.statusCode = statusCode
        this.body = body
    }

    fun setResponse(response: DefenseResponse) {
        this.response = response
        this.statusCode = response.statusCode
        this.body = String(response.body, StandardCharsets.UTF_8)
    }

    companion object {
        const val DEFAULT_MAX_ATTEMPTS = 3
    }
}
