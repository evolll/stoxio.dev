package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration

/**
 * Mutable state shared by all steps of one defense chain run.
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

    var failedChannelId: String? = null
        private set

    var succeeded: Boolean = false
        private set

    var recovered: Boolean = false
        private set

    var deferred: Boolean = false
        private set

    fun beginAttempt() {
        attempt++
    }

    fun rotateTo(newChannelId: String) {
        channelId = newChannelId
    }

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

    fun setResponse(statusCode: Int, body: String) {
        this.statusCode = statusCode
        this.body = body
    }

    companion object {
        const val DEFAULT_MAX_ATTEMPTS = 3
    }
}
