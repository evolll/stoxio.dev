package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.network.health.SourceFailureAware
import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration

/**
 * HTTP status failure shared by every client using the market RestClient.
 *
 * @author RollW
 */
class SourceHttpException(
    val statusCode: Int,
    message: String,
    override val retryAfter: Duration? = null,
) : RuntimeException(message), SourceFailureAware {

    override val failureKind: SourceFailureKind = failureKindFor(statusCode)

    companion object {

        @JvmStatic
        fun failureKindFor(statusCode: Int): SourceFailureKind = when (statusCode) {
            401, 407 -> SourceFailureKind.AUTHENTICATION_ERROR
            403, 451 -> SourceFailureKind.ACCESS_DENIED
            429 -> SourceFailureKind.RATE_LIMITED
            in REDIRECT_STATUS_RANGE -> SourceFailureKind.CAPTCHA
            else -> SourceFailureKind.TRANSIENT
        }

        private val REDIRECT_STATUS_RANGE = 300..399
    }
}
