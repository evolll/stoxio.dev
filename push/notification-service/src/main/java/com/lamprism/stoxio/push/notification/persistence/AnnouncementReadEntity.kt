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
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * The per-user read watermark for announcements: a single row per user instead of one row per
 * (user, announcement) pair. An announcement counts as read when its publish instant is at or
 * before [readUntil]. Since announcements are ordered by publish time, "mark all read" just moves
 * the watermark to now, and the model never references an announcement's internal primary key.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "announcement_read",
    uniqueConstraints = [
        UniqueConstraint(columnNames = ["user_id"], name = "uk_announcement_read_user"),
    ],
)
class AnnouncementReadEntity : DataEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Long? = null

    @Column(name = "user_id", nullable = false, unique = true)
    var userId: Long = 0

    /**
     * Announcements published at or before this instant are considered read by the user. Advances as
     * the user reads; never moves backward.
     */
    @Column(name = "read_until", nullable = false)
    var readUntil: Instant = Instant.EPOCH

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = AnnouncementReadResourceKind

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
