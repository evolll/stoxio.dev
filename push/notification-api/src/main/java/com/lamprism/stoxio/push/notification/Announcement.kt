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
 * A system announcement broadcast to all users. The active window is bounded by [publishedAt] and an
 * optional [expiresAt]; where it is surfaced is controlled by [visibility].
 *
 * @author RollW
 */
interface Announcement : TimeAttributed {
    /**
     * The stable, externally exposed id (a generated ULID). The internal auto-increment primary key
     * is never surfaced to clients.
     */
    val resourceId: String

    val type: AnnouncementType

    val title: String

    val content: String

    val visibility: AnnouncementVisibility

    /**
     * The instant the announcement starts being active.
     */
    val publishedAt: Instant

    /**
     * The instant the announcement stops being active, or null when it never expires.
     */
    val expiresAt: Instant?
}
