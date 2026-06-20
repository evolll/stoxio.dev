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

import java.time.Instant

/**
 * Manages invitation codes that may gate registration: batch generation, validation during
 * registration, usage tracing, and lifecycle (enable/disable, delete).
 *
 * @author RollW
 */
interface InvitationCodeProvider {
    /**
     * Generates [count] fresh invitation codes in one batch, all sharing the given [maxUses],
     * [expiresAt] and [metadata], owned by [operatorId].
     *
     * @param count number of codes to generate.
     * @param maxUses usable times per code; [InvitationCodeEntity.UNLIMITED_USES] means unlimited.
     * @param expiresAt expiry instant; [InvitationCodeEntity.NEVER_EXPIRES] means it never expires.
     * @param operatorId the admin user id that generated the batch, stored in created_by for tracing.
     * @param metadata free-form batch note, may be null.
     */
    fun batchGenerate(
        count: Int,
        maxUses: Int,
        expiresAt: Instant,
        operatorId: Long,
        metadata: InvitationCodeMetadata? = null,
    ): List<InvitationCodeEntity>

    /**
     * Validates that [code] is currently usable for registration. Throws when the code does not
     * exist or is unusable (disabled, expired, or exhausted). Does not consume any usage: counting is
     * deferred to [recordUsage] so a later createUser failure never leaks a use.
     */
    fun validate(code: String): InvitationCodeEntity

    /**
     * Records that [userId] registered with [code]: writes an [InvitationCodeUsageEntity] row and
     * increments the code's used count. Called inside the registration transaction after the user is
     * created, so the trace and the count stay consistent.
     */
    fun recordUsage(code: String, userId: Long)

    /**
     * Lists invitation codes, optionally filtered by the admin who created them.
     */
    fun list(createdBy: Long? = null): List<InvitationCodeEntity>

    /**
     * Lists the redemption records of the code identified by [invitationCodeId].
     */
    fun listUsages(invitationCodeId: Long): List<InvitationCodeUsageEntity>

    /**
     * Counts how many invitation codes the user identified by [userId] has redeemed. For the admin
     * user-detail dashboard; exposes only a count, not the underlying rows.
     */
    fun countUsagesByUser(userId: Long): Long

    /**
     * Enables or disables the code identified by [id].
     */
    fun setEnabled(id: Long, enabled: Boolean): InvitationCodeEntity

    /**
     * Deletes the code identified by [id]. Existing usage rows are kept for audit.
     */
    fun delete(id: Long)
}
