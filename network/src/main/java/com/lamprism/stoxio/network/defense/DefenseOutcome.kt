package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration

/**
 * Terminal result family produced by [SourceDefenseChain].
 *
 * @author RollW
 */
sealed interface DefenseOutcome {

    val channelId: String?

    companion object {

        @JvmStatic
        fun succeeded(response: DefenseResponse, channelId: String?): DefenseOutcome =
            DefenseSucceeded(response, channelId)

        @JvmStatic
        fun cleared(channelId: String?): DefenseOutcome =
            DefenseCleared(channelId)

        @JvmStatic
        fun recovered(response: DefenseResponse, channelId: String?): DefenseOutcome =
            DefenseRecovered(response, channelId)

        @JvmStatic
        fun deferred(channelId: String?): DefenseOutcome =
            DefenseDeferred(channelId)

        @JvmStatic
        fun failed(
            failureKind: SourceFailureKind,
            channelId: String?,
            retryAfter: Duration? = null,
            challengeVendor: String? = null,
        ): DefenseOutcome =
            DefenseFailed(failureKind, channelId, retryAfter, challengeVendor)
    }
}
