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
import com.lamprism.stoxio.push.notification.AnnouncementProvider
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.notification.model.AnnouncementView
import com.lamprism.stoxio.server.web.controller.notification.model.UnreadCountView
import com.lamprism.stoxio.server.web.controller.notification.model.UserAnnouncementView
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping

/**
 * User-facing announcement endpoints: the active banner set shown at the top of the app, the
 * personal notification feed with read flags, the unread count behind the bell badge, and the read
 * acknowledgements. Restricted to authenticated users.
 *
 * @author RollW
 */
@Api
class AnnouncementController(
    private val announcementProvider: AnnouncementProvider,
) {

    /**
     * The announcements currently active, shown as global banners.
     */
    @GetMapping("/announcements/active")
    fun active(): HttpResponse<List<AnnouncementView>> {
        val announcements = announcementProvider.listActive()
        return HttpResponse.success(announcements.map { AnnouncementView.from(it) })
    }

    /**
     * The caller's notification feed: every published announcement with its read flag, newest first.
     */
    @GetMapping("/announcements")
    fun feed(
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<List<UserAnnouncementView>> {
        val feed = announcementProvider.listForUser(user.userId)
        return HttpResponse.success(feed.map { UserAnnouncementView.from(it) })
    }

    /**
     * The number of announcements the caller has not yet read. Backs the bell badge.
     */
    @GetMapping("/announcements/unread-count")
    fun unreadCount(
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<UnreadCountView> {
        val count = announcementProvider.countUnread(user.userId)
        return HttpResponse.success(UnreadCountView(count))
    }

    /**
     * Marks a single announcement read by the caller.
     */
    @PutMapping("/announcements/{announcementId}/read")
    fun markRead(
        @PathVariable announcementId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<Void> {
        announcementProvider.markRead(user.userId, announcementId)
        return HttpResponse.success(null)
    }

    /**
     * Marks every published announcement read by the caller.
     */
    @PutMapping("/announcements/read")
    fun markAllRead(
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<Void> {
        announcementProvider.markAllRead(user.userId)
        return HttpResponse.success(null)
    }
}
