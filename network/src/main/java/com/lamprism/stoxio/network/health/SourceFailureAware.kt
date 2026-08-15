package com.lamprism.stoxio.network.health

import java.time.Duration

/**
 * Marker for exceptions that already carry a source-health classification.
 *
 * @author RollW
 */
interface SourceFailureAware {

    val failureKind: SourceFailureKind

    val retryAfter: Duration?
        get() = null
}
