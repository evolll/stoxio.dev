package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration

/**
 * The chain exhausted its attempts and classified the failure.
 *
 * @author RollW
 */
data class DefenseFailed(
    val failureKind: SourceFailureKind,
    override val channelId: String?,
    val retryAfter: Duration? = null,
    val challengeVendor: String? = null,
) : DefenseOutcome
