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

package com.lamprism.stoxio.push.notification

/**
 * Creates and reads per-user notifications. The inbound side ([create]) is called by producers such
 * as the scheduled-task notifier; the user-facing side backs the bell feed, the unread badge, and
 * read acknowledgements. Distinct from [AnnouncementProvider], which manages broadcast announcements.
 *
 * @author RollW
 */
interface UserNotificationProvider {

    fun create(
        userId: Long,
        type: UserNotificationType,
        title: String,
        content: String,
        details: UserNotificationDetails = GeneralUserNotificationDetails(),
        resourceId: String? = null,
        link: String? = null,
        conversationId: String? = null,
    ): UserNotification

    /**
     * The caller's notifications, newest first.
     */
    fun listForUser(userId: Long): List<UserNotification>

    /**
     * The number of unread notifications for [userId]. Backs the unread badge together with the
     * announcement count.
     */
    fun countUnread(userId: Long): Long

    /**
     * Marks one notification (by its [resourceId]) read by [userId]. Idempotent; a notification not
     * belonging to [userId] is ignored.
     */
    fun markRead(userId: Long, resourceId: String)

    /**
     * Marks every notification of [userId] read. Idempotent.
     */
    fun markAllRead(userId: Long)
}
