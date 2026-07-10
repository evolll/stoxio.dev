package com.lamprism.stoxio.agent.schedule

/**
 * Channel-level delivery summary for a fired scheduled task notification.
 *
 * @author RollW
 */
data class TaskNotificationDelivery(
    val channels: List<TaskNotificationChannelDelivery> = emptyList(),
)
