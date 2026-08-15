package com.lamprism.stoxio.network.defense

/**
 * No challenge was detected for the analyzed response.
 *
 * @author RollW
 */
data class DefenseCleared(
    override val channelId: String?,
) : DefenseOutcome
