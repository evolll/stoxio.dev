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

package com.lamprism.stoxio.push.notification.service

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.push.notification.UserNotification
import com.lamprism.stoxio.push.notification.UserNotificationDetails
import com.lamprism.stoxio.push.notification.UserNotificationProvider
import com.lamprism.stoxio.push.notification.UserNotificationType
import com.lamprism.stoxio.push.notification.persistence.UserNotificationEntity
import com.lamprism.stoxio.push.notification.persistence.UserNotificationRepository
import java.time.Instant
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * @author RollW
 */
@Service
class UserNotificationProviderImpl(
    private val repository: UserNotificationRepository,
    private val identifierGenerator: IdentifierGenerator,
) : UserNotificationProvider {

    @Transactional
    override fun create(
        userId: Long,
        type: UserNotificationType,
        title: String,
        content: String,
        details: UserNotificationDetails,
        resourceId: String?,
        link: String?,
        conversationId: String?,
    ): UserNotification {
        resourceId?.let { stableResourceId ->
            repository.findByResourceId(stableResourceId)?.let { existing ->
                require(existing.userId == userId) { "Notification resource id belongs to another user." }
                return existing
            }
        }
        val entity = UserNotificationEntity().apply {
            this.resourceId = resourceId ?: identifierGenerator.nextId()
            this.userId = userId
            this.type = type
            this.title = title
            this.content = content
            this.details = details
            this.link = link
            this.conversationId = conversationId
        }
        return repository.save(entity)
    }

    override fun listForUser(userId: Long): List<UserNotification> =
        repository.listForUser(userId)

    override fun countUnread(userId: Long): Long =
        repository.countUnread(userId)

    @Transactional
    override fun markRead(userId: Long, resourceId: String) {
        val entity = repository.findByResourceId(resourceId) ?: return
        // Ignore a notification that is not the caller's, or one already read (idempotent).
        if (entity.userId != userId || entity.readAt != null) {
            return
        }
        entity.readAt = Instant.now()
        repository.save(entity)
    }

    override fun markAllRead(userId: Long) {
        repository.markAllRead(userId, Instant.now())
    }
}
