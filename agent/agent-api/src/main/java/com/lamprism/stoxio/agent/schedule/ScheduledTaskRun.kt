package com.lamprism.stoxio.agent.schedule

import java.time.Instant

/**
 * One successful run produced by a scheduled agent task.
 *
 * @author RollW
 */
data class ScheduledTaskRun(
    val id: String,
    val taskId: String,
    val jobExecutionId: String,
    val conversationId: String?,
    val title: String,
    val summary: String?,
    val notification: TaskNotificationDelivery?,
    val createdAt: Instant,
    val updatedAt: Instant,
)
