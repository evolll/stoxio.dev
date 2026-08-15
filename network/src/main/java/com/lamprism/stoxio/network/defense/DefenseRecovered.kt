package com.lamprism.stoxio.network.defense

/**
 * A recovery step produced a usable response after one or more retries.
 *
 * @author RollW
 */
data class DefenseRecovered(
    val response: DefenseResponse,
    override val channelId: String?,
) : DefenseOutcome
