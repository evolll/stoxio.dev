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

package com.lamprism.stoxio.push.notification.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Stores per-user notifications. Queries are always scoped to one user (the feed, the unread count),
 * so they filter by user id and never scan across users.
 *
 * @author RollW
 */
@Repository
class UserNotificationRepository(
    userNotificationDao: UserNotificationDao,
) : CommonRepository<UserNotificationEntity, Long>(userNotificationDao) {

    fun findByResourceId(resourceId: String): UserNotificationEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(UserNotificationEntity_.resourceId), resourceId)
        }.orElse(null)

    /** The user's notifications, newest first. */
    fun listForUser(userId: Long): List<UserNotificationEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(UserNotificationEntity_.userId), userId) },
            Sort.by(Sort.Direction.DESC, UserNotificationEntity_.CREATED_AT),
        )

    /** Count of the user's unread (readAt is null) notifications. */
    fun countUnread(userId: Long): Long =
        count { root, _, cb ->
            cb.and(
                cb.equal(root.get(UserNotificationEntity_.userId), userId),
                cb.isNull(root.get(UserNotificationEntity_.readAt)),
            )
        }

    /** The user's unread notifications, used to mark all read in one pass. */
    fun listUnreadForUser(userId: Long): List<UserNotificationEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(UserNotificationEntity_.userId), userId),
                    cb.isNull(root.get(UserNotificationEntity_.readAt)),
                )
            },
            Sort.by(Sort.Direction.DESC, UserNotificationEntity_.CREATED_AT),
        )
}
