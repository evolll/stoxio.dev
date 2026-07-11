package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.DeliverySpec
import com.lamprism.stoxio.agent.schedule.TaskDeliveryChannelAvailability

/**
 * Keeps the standalone scheduling module honest when no server-side push integration is present.
 *
 * @author RollW
 */
class DefaultTaskDeliveryChannelAvailability : TaskDeliveryChannelAvailability {
    override fun unavailableReason(channel: String): String? = when (channel) {
        DeliverySpec.CHANNEL_EMAIL -> "Email delivery is unavailable because mail is not configured."
        else -> null
    }
}
