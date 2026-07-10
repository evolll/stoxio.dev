package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskNotificationDelivery

/**
 * Structured result returned by one scheduled task action runner.
 *
 * @author RollW
 */
data class ScheduledTaskActionResult(
    val summary: String?,
    val conversationId: String? = null,
    val notification: TaskNotificationDelivery? = null,
    val output: Map<String, Any?> = emptyMap(),
)
