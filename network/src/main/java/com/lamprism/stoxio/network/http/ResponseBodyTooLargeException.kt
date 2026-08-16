package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.network.health.SourceFailureAware
import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration

/**
 * Raised when an outbound response body exceeds the configured read limit.
 *
 * The failure is classified as [SourceFailureKind.INVALID_RESPONSE] so the defense chain does not
 * waste retries on a payload that is too large to process safely.
 *
 * @author RollW
 */
class ResponseBodyTooLargeException(
    maxBytes: Int,
) : RuntimeException("Response body exceeds $maxBytes bytes"), SourceFailureAware {

    override val failureKind: SourceFailureKind = SourceFailureKind.INVALID_RESPONSE
    override val retryAfter: Duration? = null
}
