package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskActionType
import com.lamprism.stoxio.agent.schedule.TaskNotification
import com.lamprism.stoxio.agent.schedule.TaskNotifier
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskEntity
import org.springframework.stereotype.Component

/**
 * Sends the static notification stored on a scheduled task.
 *
 * @author RollW
 */
@Component
class StaticNotifyTaskActionRunner(
    private val notifier: TaskNotifier,
) : ScheduledTaskActionRunner {
    override val type: TaskActionType = TaskActionType.STATIC_NOTIFY

    override fun run(task: ScheduledAgentTaskEntity, executionId: String): ScheduledTaskActionResult {
        val action = task.action
        val notification = notifier.notify(
            TaskNotification(
                deliveryId = executionId,
                userId = task.userId,
                title = action.title.orEmpty().ifEmpty { task.title },
                body = action.body.orEmpty(),
                link = action.link,
                channels = task.delivery.channels,
            ),
        )
        return ScheduledTaskActionResult(
            summary = action.body,
            notification = notification,
            output = mapOf("link" to action.link),
        )
    }
}
