package com.lamprism.stoxio.network.health

import java.time.Duration

/**
 * Carries the source-health channel selected for the current synchronous source request.
 *
 * The channel can change when the HTTP layer falls back from a failed proxy to direct access. The
 * final health record must follow that effective channel rather than the initial candidate.
 *
 * @author RollW
 */
class SourceRequestContext private constructor(
    private val initialKey: SourceHealthKey,
) {

    @Volatile
    var channelId: String? = initialKey.channelId
        private set

    internal var transportOutcome: TransportOutcome = TransportOutcome.NONE
        private set

    internal var transportFailureKind: SourceFailureKind? = null
        private set

    internal var transportRetryAfter: Duration? = null
        private set

    internal fun bindChannel(channelId: String) {
        this.channelId = channelId
    }

    internal fun effectiveKey(): SourceHealthKey = initialKey.withChannel(channelId)

    internal fun healthKey(): SourceHealthKey = initialKey

    internal fun healthKeyForChannel(channelId: String): SourceHealthKey =
        initialKey.withChannel(channelId)

    internal fun markTransportSuccess() {
        transportOutcome = TransportOutcome.SUCCESS
        transportFailureKind = null
        transportRetryAfter = null
    }

    internal fun markTransportFailure(
        failureKind: SourceFailureKind,
        retryAfter: Duration?,
    ) {
        transportOutcome = TransportOutcome.FAILURE
        transportFailureKind = failureKind
        transportRetryAfter = retryAfter
    }

    internal enum class TransportOutcome {
        NONE,
        SUCCESS,
        FAILURE,
    }

    companion object {

        @JvmStatic
        fun forKey(key: SourceHealthKey): SourceRequestContext = SourceRequestContext(key)
    }
}
