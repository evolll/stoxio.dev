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

package com.lamprism.stoxio.server.web.controller.notification

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.push.notification.UserNotificationProvider
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.notification.model.UnreadCountView
import com.lamprism.stoxio.server.web.controller.notification.model.UserNotificationView
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping

/**
 * The caller's personal notification feed: messages addressed to one user (scheduled-task fires,
 * price alerts, completed agent runs), distinct from the broadcast announcements served by
 * [AnnouncementController]. The bell aggregates both; the unread badge sums both counts.
 *
 * @author RollW
 */
@Api
class UserNotificationController(
    private val userNotificationProvider: UserNotificationProvider,
) {

    /**
     * The caller's notifications, newest first.
     */
    @GetMapping("/notifications")
    fun feed(
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<List<UserNotificationView>> {
        val notifications = userNotificationProvider.listForUser(user.userId)
        return HttpResponse.success(notifications.map { UserNotificationView.from(it) })
    }

    /**
     * The caller's unread notification count. Backs the bell badge together with the announcement
     * unread count.
     */
    @GetMapping("/notifications/unread-count")
    fun unreadCount(
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<UnreadCountView> {
        val count = userNotificationProvider.countUnread(user.userId)
        return HttpResponse.success(UnreadCountView(count))
    }

    /**
     * Marks a single notification read by the caller.
     */
    @PutMapping("/notifications/{notificationId}/read")
    fun markRead(
        @PathVariable notificationId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<Void> {
        userNotificationProvider.markRead(user.userId, notificationId)
        return HttpResponse.success(null)
    }

    /**
     * Marks every notification read by the caller.
     */
    @PutMapping("/notifications/read")
    fun markAllRead(
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<Void> {
        userNotificationProvider.markAllRead(user.userId)
        return HttpResponse.success(null)
    }
}
