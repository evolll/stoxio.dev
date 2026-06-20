/*
 * Copyright (C) 2023-2026 RollW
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

package com.lamprism.stoxio.security.authentication.registration.invitation

import com.lamprism.stoxio.DataEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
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
 * A single redemption of an [InvitationCodeEntity]: it ties the code to the user it registered and
 * the instant the registration happened, making the code-to-user-to-time relationship a first-class
 * record for tracing and export. [code] is denormalized from the owning code row for direct lookup.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "invitation_code_usage",
    uniqueConstraints = [
        UniqueConstraint(
            columnNames = ["invitation_code_id", "user_id"],
            name = "index__invitation_code_usage__code_user"
        )
    ],
    indexes = [
        Index(name = "idx_invitation_code_usage_code", columnList = "code"),
        Index(name = "idx_invitation_code_usage_user", columnList = "user_id"),
    ]
)
class InvitationCodeUsageEntity : DataEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Long? = null

    @Column(name = "invitation_code_id", nullable = false)
    var invitationCodeId: Long = 0

    @Column(name = "code", nullable = false, length = 64)
    var code: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    // A usage row is immutable once written: it records a single registration event, so there is no
    // separate updated_at column; the TimeAttributed contract reports the creation instant.
    override val updatedAt: Instant
        get() = createdAt

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = InvitationCodeUsageResourceKind

    @PrePersist
    fun onCreate() {
        createdAt = Instant.now()
    }
}
