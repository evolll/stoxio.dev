package com.lamprism.stoxio.network.challenge

/**
 * Normalized challenge signal produced by a [ChallengeDetector].
 *
 * @author RollW
 */
data class ChallengeSignal(
    val vendor: ChallengeVendor,
    val retryable: Boolean = true,
)
