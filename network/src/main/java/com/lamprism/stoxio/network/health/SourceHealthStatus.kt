package com.lamprism.stoxio.network.health

import java.time.Instant

data class SourceHealthStatus(
    val state: SourceHealthState,
    val consecutiveFailures: Int,
    val lastFailureKind: SourceFailureKind?,
    val suspendedUntil: Instant?,
)
