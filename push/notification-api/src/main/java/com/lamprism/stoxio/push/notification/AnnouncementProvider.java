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

package com.lamprism.stoxio.push.notification;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;

/**
 * Manages system announcements and the per-user read state. Operations management covers the full
 * lifecycle (create, list, update, toggle, delete); the user-facing operations expose the active
 * banner set, the personal notification feed, and read acknowledgements. Announcements are addressed
 * by their stable {@code resourceId}, never the internal primary key.
 *
 * @author RollW
 */
public interface AnnouncementProvider {
    /**
     * Creates an announcement. A null {@code publishedAt} means "active immediately"; a null
     * {@code expiresAt} means it never expires.
     */
    @NonNull
    Announcement create(@NonNull AnnouncementType type, @NonNull String title,
                        @NonNull String content,
                        @NonNull AnnouncementVisibility visibility,
                        @Nullable Instant publishedAt, @Nullable Instant expiresAt);

    /**
     * Replaces the mutable attributes of the announcement identified by {@code resourceId}.
     */
    @NonNull
    Announcement update(@NonNull String resourceId, @NonNull AnnouncementType type,
                        @NonNull String title, @NonNull String content,
                        @NonNull AnnouncementVisibility visibility,
                        @Nullable Instant publishedAt, @Nullable Instant expiresAt);

    @NonNull
    Announcement setVisibility(@NonNull String resourceId, @NonNull AnnouncementVisibility visibility);

    void delete(@NonNull String resourceId);

    @NonNull
    Announcement get(@NonNull String resourceId);

    /**
     * Lists every announcement, newest first. For operations management.
     */
    @NonNull
    List<Announcement> list();

    /**
     * The announcements currently active (visible as banner and within their publish window),
     * newest first. These are the global banners shown to users.
     */
    @NonNull
    List<Announcement> listActive();

    /**
     * The notification feed for {@code userId}: every published announcement paired with whether the
     * user has read it, newest first.
     */
    @NonNull
    List<UserAnnouncement> listForUser(long userId);

    /**
     * The number of published announcements {@code userId} has not yet read. Backs the unread badge.
     */
    long countUnread(long userId);

    /**
     * Marks a single announcement read by {@code userId}. Idempotent.
     */
    void markRead(long userId, @NonNull String resourceId);

    /**
     * Marks every currently published announcement read by {@code userId}. Idempotent.
     */
    void markAllRead(long userId);
}
