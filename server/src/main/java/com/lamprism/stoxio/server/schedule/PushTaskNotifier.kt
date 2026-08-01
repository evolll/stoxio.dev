/*
 * Copyright (C) 2026 RollW
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.lamprism.stoxio.server.schedule

import com.lamprism.stoxio.agent.schedule.DeliverySpec
import com.lamprism.stoxio.agent.schedule.TaskNotification
import com.lamprism.stoxio.agent.schedule.TaskNotificationChannelDelivery
import com.lamprism.stoxio.agent.schedule.TaskNotificationDelivery
import com.lamprism.stoxio.agent.schedule.TaskNotifier
import com.lamprism.stoxio.push.MessageMimeType
import com.lamprism.stoxio.push.PushMessageStrategyProvider
import com.lamprism.stoxio.push.PushType
import com.lamprism.stoxio.push.SimplePushMessageBody
import com.lamprism.stoxio.push.mail.MailConfigKeys
import com.lamprism.stoxio.push.mail.MailPushUser
import com.lamprism.stoxio.push.notification.UserNotificationParams
import com.lamprism.stoxio.push.notification.UserNotificationProvider
import com.lamprism.stoxio.push.notification.UserNotificationType
import com.lamprism.stoxio.user.UserProvider
import org.slf4j.LoggerFactory
import org.springframework.boot.mail.autoconfigure.MailProperties
import org.springframework.stereotype.Component

/**
 * Delivers a fired scheduled task's [TaskNotification] over its requested channels. Supersedes the
 * agent module's logging fallback (it is a real [TaskNotifier] bean, so `@ConditionalOnMissingBean`
 * drops the fallback). Lives in the server module because it bridges two modules the agent does not
 * depend on: the in-app notification store and the push strategies.
 *
 * Channel routing:
 * - `SYSTEM_MESSAGE` → a per-user [UserNotificationProvider] row, which the bell shows. This is the
 *   default channel, so every fired task reaches the bell.
 * - `EMAIL` → the email [com.lamprism.stoxio.push.PushMessageStrategy], resolving the user as target.
 *
 * Each channel is delivered independently so one channel failing (e.g. SMTP down) does not suppress
 * the others; the in-app notification is the durable record.
 *
 * @author RollW
 */
@Component
class PushTaskNotifier(
    private val userNotificationProvider: UserNotificationProvider,
    private val pushMessageStrategyProvider: PushMessageStrategyProvider,
    private val userProvider: UserProvider,
    private val mailProperties: MailProperties,
) : TaskNotifier {

    private val logger = LoggerFactory.getLogger(PushTaskNotifier::class.java)

    override fun notify(notification: TaskNotification): TaskNotificationDelivery {
        val channels = notification.channels.ifEmpty { listOf(DeliverySpec.CHANNEL_SYSTEM_MESSAGE) }
        val deliveries = channels.map { channel ->
            runCatching { deliver(channel, notification) }
                .getOrElse {
                    logger.warn(
                        "Task notification over {} failed for user {}",
                        channel,
                        notification.userId,
                        it
                    )
                    TaskNotificationChannelDelivery(
                        channel = channel,
                        delivered = false,
                        error = it.message ?: it::class.java.simpleName,
                    )
                }
        }
        val failedChannels = deliveries.filterNot { it.delivered }
        check(failedChannels.isEmpty()) {
            "Task notification delivery failed over ${failedChannels.joinToString { it.channel }}."
        }
        return TaskNotificationDelivery(deliveries)
    }

    private fun deliver(channel: String, notification: TaskNotification): TaskNotificationChannelDelivery {
        return when (channel) {
            DeliverySpec.CHANNEL_SYSTEM_MESSAGE -> deliverInApp(notification)
            PushType.EMAIL.name -> deliverEmail(notification)
            else -> {
                logger.warn("Unknown task notification channel '{}', skipping", channel)
                TaskNotificationChannelDelivery(
                    channel = channel,
                    delivered = false,
                    error = "UNKNOWN_CHANNEL",
                )
            }
        }
    }

    private fun deliverInApp(notification: TaskNotification): TaskNotificationChannelDelivery {
        val created = userNotificationProvider.create(
            UserNotificationParams(
                resourceId = notification.deliveryId,
                userId = notification.userId,
                type = typeOf(notification),
                title = notification.title,
                content = notification.body,
                link = notification.link,
                conversationId = notification.conversationId,
            ),
        )
        return TaskNotificationChannelDelivery(
            channel = DeliverySpec.CHANNEL_SYSTEM_MESSAGE,
            delivered = true,
            notificationId = created.resourceId,
        )
    }

    private fun deliverEmail(notification: TaskNotification): TaskNotificationChannelDelivery {
        if (MailConfigKeys.isDisabled(mailProperties.host)) {
            logger.debug("Mail disabled; skipping email task notification for user {}", notification.userId)
            return TaskNotificationChannelDelivery(
                channel = PushType.EMAIL.name,
                delivered = false,
                error = "MAIL_DISABLED",
            )
        }
        val target = userProvider.getUser(notification.userId)
        val strategy = pushMessageStrategyProvider.getPushMessageStrategy(PushType.EMAIL)
        strategy.push(
            MailPushUser(mailProperties.username, mailProperties.properties[MailConfigKeys.SENDER_NAME.key.name]),
            target,
            SimplePushMessageBody(notification.title, notification.body, MessageMimeType.PLAIN_TEXT),
        )
        return TaskNotificationChannelDelivery(channel = PushType.EMAIL.name, delivered = true)
    }

    /** A notification carrying a deep-link is an alert (price cross); otherwise general info. */
    private fun typeOf(notification: TaskNotification): UserNotificationType =
        if (notification.link != null) {
            UserNotificationType.ALERT
        } else {
            UserNotificationType.INFO
        }
}
