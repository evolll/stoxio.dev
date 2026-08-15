package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration

/**
 * The single result produced by [SourceDefenseChain].
 *
 * @author RollW
 */
data class DefenseOutcome(
    val status: DefenseOutcomeStatus,
    val failureKind: SourceFailureKind? = null,
    val retryAfter: Duration? = null,
    val channelId: String? = null,
    val challengeVendor: String? = null,
) {

    companion object {

        @JvmStatic
        fun succeeded(channelId: String?): DefenseOutcome =
            DefenseOutcome(DefenseOutcomeStatus.SUCCEEDED, channelId = channelId)

        @JvmStatic
        fun recovered(channelId: String?): DefenseOutcome =
            DefenseOutcome(DefenseOutcomeStatus.RECOVERED, channelId = channelId)

        @JvmStatic
        fun deferred(channelId: String?): DefenseOutcome =
            DefenseOutcome(DefenseOutcomeStatus.DEFERRED, channelId = channelId)

        @JvmStatic
        fun failed(
            failureKind: SourceFailureKind,
            channelId: String?,
            retryAfter: Duration? = null,
            challengeVendor: String? = null,
        ): DefenseOutcome =
            DefenseOutcome(
                DefenseOutcomeStatus.FAILED,
                failureKind,
                retryAfter,
                channelId,
                challengeVendor,
            )
    }
}
