package com.lamprism.stoxio.network.defense

/**
 * The transport request completed with a usable response.
 *
 * @author RollW
 */
data class DefenseSucceeded(
    val response: DefenseResponse,
    override val channelId: String?,
) : DefenseOutcome
