package com.lamprism.stoxio.server.web.controller.notification.model

import com.lamprism.stoxio.push.notification.UserNotification
import com.lamprism.stoxio.push.notification.UserNotificationDetails
import com.lamprism.stoxio.push.notification.UserNotificationType
import java.time.Instant

/**
 * A per-user notification as returned to the client. Exposes the stable [id] (the entity's resourceId,
 * never the internal primary key); read state is the [readAt] instant (null = unread), matching the
 * client's notification feed model shared with the announcement feed.
 *
 * @author RollW
 */
data class UserNotificationView(
    val id: String,
    val type: UserNotificationType,
    val title: String,
    val content: String,
    val details: UserNotificationDetails,
    val link: String?,
    val conversationId: String?,
    val readAt: Instant?,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        @JvmStatic
        fun from(notification: UserNotification): UserNotificationView = UserNotificationView(
            id = notification.resourceId,
            type = notification.type,
            title = notification.title,
            content = notification.content,
            details = notification.details,
            link = notification.link,
            conversationId = notification.conversationId,
            readAt = notification.readAt,
            createdAt = notification.createdAt,
            updatedAt = notification.updatedAt,
        )
    }
}
