package com.lamprism.stoxio.agent.schedule

import com.fasterxml.jackson.annotation.JsonInclude
import java.util.Locale

/**
 * How a fired task reaches the user. [channels] are push-channel names (matching the push module's
 * channel names, e.g. "SYSTEM_MESSAGE", "EMAIL"); the mapping to a concrete push strategy happens at
 * the delivery boundary so this module need not depend on the push module. Every fired task lands in
 * the in-app notification bell, which the SYSTEM_MESSAGE channel feeds, so that is the default.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class DeliverySpec(
    val channels: List<String> = listOf(CHANNEL_SYSTEM_MESSAGE),
) {

    companion object {
        const val CHANNEL_SYSTEM_MESSAGE: String = "SYSTEM_MESSAGE"
        const val CHANNEL_EMAIL: String = "EMAIL"

        fun systemMessage(): DeliverySpec = of(emptyList())

        fun of(requestedChannels: Collection<String>?): DeliverySpec {
            val channels = requestedChannels.orEmpty().map { channel ->
                require(channel.isNotBlank()) { "Delivery channels must not be blank." }
                channel.trim().uppercase(Locale.ROOT)
            }.distinct()
            val unsupportedChannels = channels.filter { channel ->
                channel != CHANNEL_SYSTEM_MESSAGE && channel != CHANNEL_EMAIL
            }
            require(unsupportedChannels.isEmpty()) {
                "Unsupported delivery channels: ${unsupportedChannels.joinToString(", ")}."
            }
            return DeliverySpec(
                listOf(CHANNEL_SYSTEM_MESSAGE) + channels.filter { it != CHANNEL_SYSTEM_MESSAGE },
            )
        }
    }
}
