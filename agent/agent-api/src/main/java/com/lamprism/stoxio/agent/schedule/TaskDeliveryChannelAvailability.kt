package com.lamprism.stoxio.agent.schedule

/**
 * Reports whether a task notification channel can be selected at creation time.
 *
 * @author RollW
 */
interface TaskDeliveryChannelAvailability {
    fun unavailableReason(channel: String): String?
}
