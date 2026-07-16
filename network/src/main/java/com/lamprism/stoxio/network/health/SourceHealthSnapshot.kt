package com.lamprism.stoxio.network.health

import java.time.Instant

/**
 * Stable source health state retained across process restarts.
 *
 * @author RollW
 */
data class SourceHealthSnapshot(
    val state: SourceHealthState,
    val consecutiveFailures: Int,
    val lastFailureKind: SourceFailureKind?,
    val suspendedUntil: Instant?,
) {
    init {
        require(consecutiveFailures >= 0) { "consecutiveFailures must not be negative" }
    }
}
