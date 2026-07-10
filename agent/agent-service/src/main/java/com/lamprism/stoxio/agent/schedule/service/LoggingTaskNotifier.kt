package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskNotification
import com.lamprism.stoxio.agent.schedule.TaskNotificationChannelDelivery
import com.lamprism.stoxio.agent.schedule.TaskNotificationDelivery
import com.lamprism.stoxio.agent.schedule.TaskNotifier
import org.slf4j.LoggerFactory

/**
 * Fallback [TaskNotifier] used until the server module wires real push delivery. Logs the
 * notification instead of delivering it, so the scheduling core is fully exercisable on its own. Not
 * a component: it is registered as a [org.springframework.context.annotation.Bean] guarded by
 * `@ConditionalOnMissingBean` in [TaskSchedulingFallbackConfig], so the server's push-backed
 * implementation supersedes it reliably (component-scan order would not guarantee that).
 *
 * @author RollW
 */
class LoggingTaskNotifier : TaskNotifier {

    private val logger = LoggerFactory.getLogger(LoggingTaskNotifier::class.java)

    override fun notify(notification: TaskNotification): TaskNotificationDelivery {
        logger.info(
            "[task-notify] (no delivery wired) user={} title='{}' channels={} link={}",
            notification.userId,
            notification.title,
            notification.channels,
            notification.link,
        )
        return TaskNotificationDelivery(
            notification.channels.map { channel ->
                TaskNotificationChannelDelivery(channel = channel, delivered = false, error = "NOTIFIER_NOT_WIRED")
            },
        )
    }
}
