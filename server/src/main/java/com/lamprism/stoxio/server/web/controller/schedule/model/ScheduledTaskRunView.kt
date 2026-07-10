package com.lamprism.stoxio.server.web.controller.schedule.model

import com.lamprism.stoxio.agent.schedule.TaskNotificationDelivery
import java.time.Instant
import com.lamprism.stoxio.agent.schedule.ScheduledTaskRun as DomainScheduledTaskRun

/**
 * A successful run produced by a scheduled agent task.
 *
 * @author RollW
 */
data class ScheduledTaskRunView(
    val id: String,
    val taskId: String,
    val jobExecutionId: String,
    val conversationId: String?,
    val title: String,
    val summary: String?,
    val notification: TaskNotificationDelivery?,
    val createdAt: Instant,
) {
    companion object {
        @JvmStatic
        fun from(run: DomainScheduledTaskRun): ScheduledTaskRunView = ScheduledTaskRunView(
            id = run.id,
            taskId = run.taskId,
            jobExecutionId = run.jobExecutionId,
            conversationId = run.conversationId,
            title = run.title,
            summary = run.summary,
            notification = run.notification,
            createdAt = run.createdAt,
        )
    }
}
