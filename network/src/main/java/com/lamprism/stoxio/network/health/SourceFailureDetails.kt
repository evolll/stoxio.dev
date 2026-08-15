package com.lamprism.stoxio.network.health

import java.time.Duration

/**
 * Resolved failure classification for one outbound request.
 *
 * @author RollW
 */
data class SourceFailureDetails(
    val kind: SourceFailureKind,
    val retryAfter: Duration? = null,
) {

    companion object {

        @JvmStatic
        fun from(cause: Throwable?): SourceFailureDetails {
            var current = cause
            while (current != null) {
                if (current is SourceFailureAware) {
                    return SourceFailureDetails(current.failureKind, current.retryAfter)
                }
                current = current.cause
            }
            return SourceFailureDetails(SourceFailureKind.TRANSIENT)
        }
    }
}
