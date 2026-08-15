package com.lamprism.stoxio.network.defense

/**
 * A background unblock attempt is running; the caller should back off.
 *
 * @author RollW
 */
data class DefenseDeferred(
    override val channelId: String?,
) : DefenseOutcome
