package com.lamprism.stoxio.agent.schedule

import com.fasterxml.jackson.annotation.JsonInclude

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

        fun systemMessage(): DeliverySpec = DeliverySpec(listOf(CHANNEL_SYSTEM_MESSAGE))
    }
}
