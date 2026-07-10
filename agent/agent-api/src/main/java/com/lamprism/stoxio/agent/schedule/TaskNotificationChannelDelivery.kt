package com.lamprism.stoxio.agent.schedule

/**
 * Delivery result for one requested task notification channel.
 *
 * @author RollW
 */
data class TaskNotificationChannelDelivery(
    val channel: String,
    val delivered: Boolean,
    val notificationId: String? = null,
    val error: String? = null,
)
