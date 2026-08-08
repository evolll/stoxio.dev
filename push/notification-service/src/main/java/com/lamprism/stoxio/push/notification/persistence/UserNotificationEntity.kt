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

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.push.notification.GeneralUserNotificationDetails
import com.lamprism.stoxio.push.notification.UserNotification
import com.lamprism.stoxio.push.notification.UserNotificationDetails
import com.lamprism.stoxio.push.notification.UserNotificationType
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * A per-user notification row. Unlike [AnnouncementEntity], read state is intrinsic ([readAt]) since
 * the notification has a single recipient ([userId]).
 *
 * Dual identity, matching the announcement entities: [id] is the internal auto-increment primary key,
 * [resourceId] is the stable generated id exposed to clients.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "user_notification",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_user_notification_resource_id", columnNames = ["resource_id"]),
    ],
    indexes = [
        // The feed and the unread count both query by user, newest first / unread only.
        Index(name = "idx_user_notification_user", columnList = "user_id, created_at"),
        Index(name = "idx_user_notification_unread", columnList = "user_id, read_at"),
    ],
)
class UserNotificationEntity : DataEntity<Long>, UserNotification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    override var resourceId: String = ""

    @Column(name = "user_id", nullable = false)
    override var userId: Long = 0

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    override var type: UserNotificationType = UserNotificationType.INFO

    @Column(name = "title", nullable = false, length = 256)
    override var title: String = ""

    @Column(name = "content", columnDefinition = "text", nullable = false)
    override var content: String = ""

    @Convert(converter = UserNotificationDetailsConverter::class)
    @Column(name = "details", columnDefinition = "text", nullable = false)
    override var details: UserNotificationDetails = GeneralUserNotificationDetails()

    @Column(name = "link", length = 128)
    override var link: String? = null

    @Column(name = "conversation_id", length = 64)
    override var conversationId: String? = null

    @Column(name = "read_at")
    override var readAt: Instant? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    // A notification's mutable state is only read_at, which is not a business "update" instant; the
    // TimeAttributed contract reports the creation instant.
    override val updatedAt: Instant
        get() = createdAt

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = UserNotificationResourceKind

    @PrePersist
    fun onCreate() {
        createdAt = Instant.now()
    }
}
