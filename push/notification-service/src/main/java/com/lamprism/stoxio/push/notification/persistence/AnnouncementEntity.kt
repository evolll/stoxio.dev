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
import com.lamprism.stoxio.push.notification.Announcement
import com.lamprism.stoxio.push.notification.AnnouncementType
import com.lamprism.stoxio.push.notification.AnnouncementVisibility
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * A system announcement row. Broadcast to all users; the active window is bounded by [publishedAt]
 * and an optional [expiresAt]; where it is surfaced is controlled by [visibility].
 *
 * Dual identity: [id] is the internal auto-increment primary key, [resourceId] is the stable
 * generated id exposed to clients (this row is shown directly to users, so its external handle must
 * not leak the sequential primary key).
 *
 * @author RollW
 */
@Entity
@Table(
    name = "announcement",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_announcement_resource_id", columnNames = ["resource_id"]),
    ],
    indexes = [
        Index(name = "idx_announcement_published_at", columnList = "published_at"),
        Index(name = "idx_announcement_visibility", columnList = "visibility"),
    ],
)
class AnnouncementEntity : DataEntity<Long>, Announcement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    override var resourceId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    override var type: AnnouncementType = AnnouncementType.INFO

    @Column(name = "title", nullable = false, length = 256)
    override var title: String = ""

    @Column(name = "content", columnDefinition = "text", nullable = false)
    override var content: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 20)
    override var visibility: AnnouncementVisibility = AnnouncementVisibility.ALL

    @Column(name = "published_at", nullable = false)
    override var publishedAt: Instant = Instant.EPOCH

    @Column(name = "expires_at")
    override var expiresAt: Instant? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = AnnouncementResourceKind

    @PrePersist
    fun onCreate() {
        val now = Instant.now()
        createdAt = now
        updatedAt = now
    }

    @PreUpdate
    fun onUpdate() {
        updatedAt = Instant.now()
    }
}
