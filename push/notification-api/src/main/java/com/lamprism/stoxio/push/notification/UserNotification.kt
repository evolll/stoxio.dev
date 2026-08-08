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

import com.lamprism.stoxio.TimeAttributed
import java.time.Instant

/**
 * A notification addressed to a single user, distinct from an [Announcement] (which is broadcast to
 * everyone). Scheduled-task fires, price alerts, and other system- or agent-generated messages land
 * here; the in-app bell shows these alongside the active announcements.
 *
 * Read state is intrinsic ([readAt] is null until the user reads it) because a per-user notification
 * has exactly one recipient — unlike an announcement, which needs a separate per-user read table.
 *
 * @author RollW
 */
interface UserNotification : TimeAttributed {
    /**
     * The stable, externally exposed id (a generated ULID). The internal auto-increment primary key
     * is never surfaced to clients.
     */
    val resourceId: String

    val userId: Long

    val type: UserNotificationType

    val title: String

    val content: String

    /**
     * Versioned, typed details for notification-specific content.
     */
    val details: UserNotificationDetails

    /**
     * An optional canonical instrumentId the notification deep-links to (e.g. the instrument a price
     * alert fired on), or null.
     */
    val link: String?

    /**
     * For a notification produced by an AGENT_RUN scheduled task, the conversation thread the full
     * answer was appended to, so the client can open it. Null otherwise.
     */
    val conversationId: String?

    /**
     * The instant the user read this notification, or null while unread.
     */
    val readAt: Instant?
}
