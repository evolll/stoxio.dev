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
import com.lamprism.stoxio.security.authentication.registration.invitation.InvitationCodeEntity.Companion.NEVER_EXPIRES
import com.lamprism.stoxio.security.authentication.registration.invitation.InvitationCodeEntity.Companion.UNLIMITED_USES
import jakarta.persistence.Column
import jakarta.persistence.Convert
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
 * An invitation code that may gate registration. A code can be used up to [maxUses] times
 * ([UNLIMITED_USES] means no cap) until it expires at [expiresAt] ([NEVER_EXPIRES] means it never
 * does) or is disabled.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "invitation_code",
    uniqueConstraints = [
        UniqueConstraint(columnNames = ["code"], name = "index__invitation_code")
    ]
)
class InvitationCodeEntity : DataEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Long? = null

    @Column(name = "code", nullable = false, length = 64)
    var code: String = ""

    @Column(name = "max_uses", nullable = false)
    var maxUses: Int = InvitationCodeRules.UNLIMITED_USES

    @Column(name = "used_count", nullable = false)
    var usedCount: Int = 0

    @Column(name = "expires_at", nullable = false)
    var expiresAt: Instant = InvitationCodeRules.NEVER_EXPIRES

    @Column(name = "created_by", nullable = false)
    var createdBy: Long = 0

    @Column(name = "enabled", nullable = false)
    var enabled: Boolean = true

    @Convert(converter = InvitationCodeMetadataConverter::class)
    @Column(name = "metadata", columnDefinition = "text")
    var metadata: InvitationCodeMetadata? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = InvitationCodeResourceKind

    fun isExpired(): Boolean {
        return expiresAt != InvitationCodeRules.NEVER_EXPIRES && Instant.now().isAfter(expiresAt)
    }

    fun isUsable(): Boolean {
        return enabled && !isExpired() &&
                (maxUses == InvitationCodeRules.UNLIMITED_USES || usedCount < maxUses)
    }

    fun incrementUsedCount() {
        usedCount += 1
    }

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

    companion object {
        const val UNLIMITED_USES = InvitationCodeRules.UNLIMITED_USES
        val NEVER_EXPIRES: Instant = InvitationCodeRules.NEVER_EXPIRES
    }
}
